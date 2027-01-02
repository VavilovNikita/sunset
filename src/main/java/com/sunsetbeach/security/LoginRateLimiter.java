package com.sunsetbeach.security;

import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** The limits on {@code POST /auth/login}. See {@link LoginAttemptLimiter}. */
@Component
public class LoginRateLimiter extends LoginAttemptLimiter {

    @Autowired
    public LoginRateLimiter(Clock clock, ObjectProvider<KnownLoginAddresses> remembered) {
        super(clock, remembered.getIfAvailable());
    }

    LoginRateLimiter(Clock clock) {
        super(clock, null);
    }
}
