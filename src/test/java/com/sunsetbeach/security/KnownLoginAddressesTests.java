package com.sunsetbeach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.TooManyRequestsException;
import com.sunsetbeach.AbstractIntegrationTest;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** A restart must not turn the receptionist's own address into a stranger's (V201). */
@SpringBootTest
class KnownLoginAddressesTests extends AbstractIntegrationTest {

    @Autowired private KnownLoginAddresses addresses;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Clock clock;

    private static class Limiter extends LoginAttemptLimiter {
        Limiter(Clock clock, KnownLoginAddresses addresses) {
            super(clock, addresses);
        }
    }

    @Test
    void anAddressThatSignedInBefore_isStillKnownToANewInstance() {
        String account = "known-" + UUID.randomUUID() + "@example.com";
        new Limiter(clock, addresses).begin("198.51.100.7", account).succeeded();

        Limiter afterRestart = new Limiter(clock, addresses);
        for (int i = 0; i < 30; i++) {
            afterRestart.begin("203.0.113." + i, account);
        }
        assertThatThrownBy(() -> afterRestart.begin("203.0.113.200", account)).isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> afterRestart.begin("198.51.100.7", account)).doesNotThrowAnyException();
        assertThat(jdbc.queryForList("SELECT \"pair\" FROM \"KnownLoginAddress\"", String.class)).noneMatch(p -> p.contains("198.51") || p.contains("@"));
    }
}
