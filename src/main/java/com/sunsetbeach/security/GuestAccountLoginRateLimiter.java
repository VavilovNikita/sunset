package com.sunsetbeach.security;

import java.time.Clock;
import org.springframework.stereotype.Component;

/** The limits on {@code POST /guest-auth/login} - counted apart from the staff sign-in's. See {@link LoginAttemptLimiter}. */
@Component
public class GuestAccountLoginRateLimiter extends LoginAttemptLimiter {

    public GuestAccountLoginRateLimiter(Clock clock) {
        super(clock);
    }
}
