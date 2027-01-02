package com.sunsetbeach.security;

import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** The limits on {@code POST /guest-auth/login} - counted apart from the staff sign-in's. See {@link LoginAttemptLimiter}. */
@Component
public class GuestAccountLoginRateLimiter extends LoginAttemptLimiter {

    @Autowired
    public GuestAccountLoginRateLimiter(Clock clock, ObjectProvider<KnownLoginAddresses> remembered) {
        super(clock, remembered.getIfAvailable());
    }

    GuestAccountLoginRateLimiter(Clock clock) {
        super(clock, null);
    }
}
