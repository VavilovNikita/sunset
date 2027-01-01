package com.sunsetbeach.security;

import java.time.Clock;
import org.springframework.stereotype.Component;

/** The limits on {@code POST /auth/login}. See {@link LoginAttemptLimiter}. */
@Component
public class LoginRateLimiter extends LoginAttemptLimiter {

    public LoginRateLimiter(Clock clock) {
        super(clock);
    }
}
