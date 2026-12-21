// Limits SOS help offers per user.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import com.pettis.common.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * In-memory sliding-window limit for SOS help offers, in the same style as NearbyRateLimiter: at most
 * {@link #PER_HOUR} offers per user per hour. A refused attempt is not recorded. Memory is bounded and limits reset
 * on restart (a spam brake, not a security boundary).
 */
@Component
public class SosOfferRateLimiter {

    public static final int PER_HOUR = 10;
    public static final Duration WINDOW = Duration.ofHours(1);
    static final int MAX_KEYS = 10_000;
    public static final String TOO_MANY = "You have sent " + PER_HOUR
            + " offers in the last hour. Please wait a little before offering again.";

    private final Supplier<Instant> clock;
    private final int limit;
    private final Map<Long, Deque<Instant>> hits = new HashMap<>();

    @Autowired
    public SosOfferRateLimiter() {
        this(Instant::now, PER_HOUR);
    }

    /** For tests. */
    public SosOfferRateLimiter(Supplier<Instant> clock, int limit) {
        this.clock = clock;
        this.limit = limit;
    }

    // ===== IMPORTANT: rate limit, returns 429 when a user does this too often =====
    /** Records one offer for the user, or throws a 429 ApiException when the limit is reached. */
    public void check(Long userId) {
        if (!tryAcquire(userId)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, TOO_MANY);
        }
    }

    public synchronized boolean tryAcquire(Long userId) {
        Instant now = clock.get();
        Instant since = now.minus(WINDOW);
        if (hits.size() >= MAX_KEYS) {
            hits.values().forEach(d -> prune(d, since));
            hits.values().removeIf(Deque::isEmpty);
            if (hits.size() >= MAX_KEYS) {
                hits.clear();
            }
        }
        Deque<Instant> d = hits.computeIfAbsent(userId, k -> new ArrayDeque<>());
        prune(d, since);
        if (d.size() >= limit) {
            return false;
        }
        d.addLast(now);
        return true;
    }

    private static void prune(Deque<Instant> d, Instant since) {
        while (!d.isEmpty() && !d.peekFirst().isAfter(since)) {
            d.pollFirst();
        }
    }
}
