package com.sunsetbeach.security;

import com.sunsetbeach.error.TooManyRequestsException;
import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Per-address sliding-window limiter for the unauthenticated {@code POST /public/contact}. Every
 * accepted message is an email to each administrator and manager, so the budget is small. Same
 * in-memory shape as {@link PublicQuoteRateLimiter}, own bucket.
 */
@Component
public class ContactRateLimiter {

    static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofHours(1);

    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    public void checkAllowedAndRecord(String ip) {
        Deque<Instant> attempts = attemptsByIp.computeIfAbsent(ip, k -> new ConcurrentLinkedDeque<>());
        if (countRecent(attempts) >= MAX_ATTEMPTS) {
            throw new TooManyRequestsException("Too many messages from this address. Please try again later, or email or call us.");
        }
        attempts.addLast(Instant.now());
    }

    /** Drops buckets with nothing left in the window (see {@link SlidingWindowBuckets}). */
    @Scheduled(fixedDelay = SlidingWindowBuckets.SWEEP_INTERVAL_MS)
    void evictIdle() {
        SlidingWindowBuckets.evictIdle(attemptsByIp, WINDOW);
    }

    private int countRecent(Deque<Instant> attempts) {
        Instant cutoff = Instant.now().minus(WINDOW);
        Instant oldest;
        while ((oldest = attempts.peekFirst()) != null && oldest.isBefore(cutoff)) {
            attempts.pollFirst();
        }
        return attempts.size();
    }
}
