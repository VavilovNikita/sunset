package com.sunsetbeach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTests {

    private static final class SteppingClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T03:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final SteppingClock clock = new SteppingClock();
    private final LoginRateLimiter limiter = new LoginRateLimiter(clock);

    private void refused(String ip, String email) {
        assertThatThrownBy(() -> limiter.begin(ip, email)).isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void aBurstOfParallelAttempts_isCountedBeforeThePasswordIsChecked() throws Exception {
        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CyclicBarrier barrier = new CyclicBarrier(threads);
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    barrier.await();
                    try {
                        limiter.begin("203.0.113.1", "cashier@example.com");
                        return true;
                    } catch (TooManyRequestsException e) {
                        return false;
                    }
                }));
            }
            int passed = 0;
            for (Future<Boolean> r : results) {
                passed += r.get() ? 1 : 0;
            }
            assertThat(passed).isEqualTo(LoginAttemptLimiter.PER_ADDRESS_AND_ACCOUNT);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rightPasswords_neverUseTheLimitsUp() {
        for (int i = 0; i < 200; i++) {
            limiter.begin("203.0.113.1", "person" + i % 7 + "@example.com").succeeded();
        }
        assertThatCode(() -> limiter.begin("203.0.113.1", "new@example.com")).doesNotThrowAnyException();
    }

    @Test
    void manyAccountsFromOneAddress_areLimitedTogether_otherAddressesAndKnownPeopleAreNot() {
        limiter.begin("203.0.113.1", "reception@example.com").succeeded();
        for (int i = 0; i < LoginAttemptLimiter.PER_ADDRESS; i++) {
            limiter.begin("203.0.113.1", "made-up" + i + "@example.com");
        }
        refused("203.0.113.1", "one-more@example.com");
        assertThatCode(() -> limiter.begin("203.0.113.2", "one-more@example.com")).doesNotThrowAnyException();
        // Somebody on the hotel's Wi-Fi guessing must not keep the receptionist out.
        assertThatCode(() -> limiter.begin("203.0.113.1", "reception@example.com")).doesNotThrowAnyException();

        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThatCode(() -> limiter.begin("203.0.113.1", "one-more@example.com")).doesNotThrowAnyException();
    }

    @Test
    void oneAccountFromManyAddresses_isLimited_butNotFromWhereItsOwnerSignsIn() {
        limiter.begin("203.0.113.1", "Owner@example.com").succeeded();
        for (int i = 0; i < LoginAttemptLimiter.PER_ACCOUNT; i++) {
            limiter.begin("198.51.100." + i, "owner@example.com");
        }
        refused("198.51.100.200", "owner@example.com");
        assertThatCode(() -> limiter.begin("203.0.113.1", "owner@example.com")).doesNotThrowAnyException();

        // A refused attempt is not counted, so trying on does not prolong the wait.
        clock.now = clock.now.plus(Duration.ofMinutes(14));
        refused("198.51.100.200", "owner@example.com");
        clock.now = clock.now.plus(Duration.ofMinutes(2));
        assertThatCode(() -> limiter.begin("198.51.100.200", "owner@example.com")).doesNotThrowAnyException();
    }

    @Test
    void anAttemptGivenBack_isNotCounted() {
        for (int i = 0; i < 20; i++) {
            limiter.begin("203.0.113.1", "guest@example.com").giveBack();
        }
        assertThatCode(() -> limiter.begin("203.0.113.1", "guest@example.com")).doesNotThrowAnyException();
    }

    @Test
    void theSweep_forgetsWhatIsOver() {
        limiter.begin("203.0.113.1", "guest@example.com");
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        limiter.evictIdle();
        for (int i = 0; i < LoginAttemptLimiter.PER_ADDRESS_AND_ACCOUNT; i++) {
            limiter.begin("203.0.113.1", "guest@example.com");
        }
        refused("203.0.113.1", "guest@example.com");
    }
}
