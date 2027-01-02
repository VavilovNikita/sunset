package com.sunsetbeach.security;

import com.sunsetbeach.error.TooManyRequestsException;
import com.sunsetbeach.error.UnauthorizedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * In-memory limits on password guessing, shared by the staff and the guest sign-in (each has its own
 * instance, so a flood of one never locks out the other). Single-instance only, like every limiter here.
 *
 * <p>An attempt is counted <em>before</em> the password is checked and given back if the password was
 * right: counting failures afterwards let a burst of parallel requests all pass the check before the
 * first of them was counted. Three limits, all over failed attempts only:
 * <ul>
 *   <li>one account from one address: {@value #PER_ADDRESS_AND_ACCOUNT} in 15 minutes;
 *   <li>one address over all accounts: {@value #PER_ADDRESS} in 15 minutes - one password tried on many
 *       accounts. The whole hotel is one address, so a right password never uses this up;
 *   <li>one account over all addresses: {@value #PER_ACCOUNT} in 15 minutes.
 * </ul>
 * An address this account has signed in from lately is held to the first limit only. Otherwise a stranger
 * could keep a receptionist out by guessing from elsewhere, or a visitor on the hotel's Wi-Fi the whole staff.
 */
abstract class LoginAttemptLimiter {

    static final int PER_ADDRESS_AND_ACCOUNT = 5;
    static final int PER_ADDRESS = 30;
    static final int PER_ACCOUNT = 30;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration KNOWN_ADDRESS_FOR = Duration.ofDays(30);

    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> byPair = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Instant>> byAddress = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Instant>> byAccount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> lastSuccess = new ConcurrentHashMap<>();

    private final KnownLoginAddresses remembered;

    /** @param remembered where known addresses outlive a restart; null keeps them in memory only */
    LoginAttemptLimiter(Clock clock, KnownLoginAddresses remembered) {
        this.clock = clock;
        this.remembered = remembered;
    }

    private String scope() {
        return getClass().getSimpleName();
    }

    /** One counted attempt. Left alone it stays counted as a failure. */
    public final class Attempt {
        private final String address;
        private final String account;
        private final Instant at;

        private Attempt(String address, String account, Instant at) {
            this.address = address;
            this.account = account;
            this.at = at;
        }

        /** The password was right: the attempt is given back and this pair starts afresh. */
        public void succeeded() {
            Instant now = clock.instant();
            synchronized (LoginAttemptLimiter.this) {
                giveBack();
                byPair.remove(address + "|" + account);
                lastSuccess.put(address + "|" + account, now);
            }
            if (remembered != null) {
                remembered.remember(scope(), address + "|" + account, now);
            }
        }

        /** It was not a guess (an unverified account with the right password, an outage): not counted, nothing else changes. */
        public void giveBack() {
            synchronized (LoginAttemptLimiter.this) {
                remove(byPair, address + "|" + account);
                remove(byAddress, address);
                remove(byAccount, account);
            }
        }

        private void remove(ConcurrentHashMap<String, Deque<Instant>> buckets, String key) {
            Deque<Instant> attempts = buckets.get(key);
            if (attempts != null) {
                attempts.removeLastOccurrence(at);
            }
        }
    }

    /** Counts the attempt or refuses it (429); a refused one is not counted, so a lock-out is never prolonged by trying. */
    public Attempt begin(String ip, String email) {
        String account = email.trim().toLowerCase(Locale.ROOT);
        String pair = ip + "|" + account;
        // Outside the lock: a database that answers slowly must not queue every sign-in behind one.
        if (remembered != null && !lastSuccess.containsKey(pair)) {
            Instant before = remembered.lastSuccess(scope(), pair);
            if (before != null) {
                lastSuccess.putIfAbsent(pair, before);
            }
        }
        return count(ip, account, pair);
    }

    private synchronized Attempt count(String ip, String account, String pair) {
        Instant now = clock.instant();
        Instant success = lastSuccess.get(pair);
        boolean known = success != null && success.isAfter(now.minus(KNOWN_ADDRESS_FOR));
        if (recent(byPair, pair, now) >= PER_ADDRESS_AND_ACCOUNT
                || (!known && (recent(byAddress, ip, now) >= PER_ADDRESS || recent(byAccount, account, now) >= PER_ACCOUNT))) {
            throw new TooManyRequestsException("Too many failed login attempts. Try again later.");
        }
        add(byPair, pair, now);
        add(byAddress, ip, now);
        add(byAccount, account, now);
        return new Attempt(ip, account, now);
    }

    /** Runs something that first checks this account's password: a wrong one ({@link UnauthorizedException}) is counted, any other failure is not. */
    public <T> T guard(String ip, String email, Supplier<T> action) {
        Attempt attempt = begin(ip, email);
        T result;
        try {
            result = action.get();
        } catch (UnauthorizedException e) {
            throw e;
        } catch (RuntimeException e) {
            attempt.giveBack();
            throw e;
        }
        attempt.succeeded();
        return result;
    }

    /** Drops buckets with nothing left in the window (see {@link SlidingWindowBuckets}). */
    @Scheduled(fixedDelay = SlidingWindowBuckets.SWEEP_INTERVAL_MS)
    void evictIdle() {
        evictFromMemory();
        if (remembered != null) {
            remembered.forgetBefore(clock.instant().minus(KNOWN_ADDRESS_FOR));
        }
    }

    private synchronized void evictFromMemory() {
        SlidingWindowBuckets.evictIdle(byPair, WINDOW, clock.instant());
        SlidingWindowBuckets.evictIdle(byAddress, WINDOW, clock.instant());
        SlidingWindowBuckets.evictIdle(byAccount, WINDOW, clock.instant());
        Instant cutoff = clock.instant().minus(KNOWN_ADDRESS_FOR);
        lastSuccess.values().removeIf(at -> at.isBefore(cutoff));
    }

    private static void add(ConcurrentHashMap<String, Deque<Instant>> buckets, String key, Instant now) {
        buckets.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>()).addLast(now);
    }

    private static int recent(ConcurrentHashMap<String, Deque<Instant>> buckets, String key, Instant now) {
        Deque<Instant> attempts = buckets.get(key);
        if (attempts == null) {
            return 0;
        }
        Instant cutoff = now.minus(WINDOW);
        attempts.removeIf(at -> at.isBefore(cutoff));
        return attempts.size();
    }
}
