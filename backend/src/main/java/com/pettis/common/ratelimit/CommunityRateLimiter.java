// Shared sliding-window limit for community actions.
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
import org.springframework.http.HttpStatus;

/**
 * In-memory sliding-window limit per user, in the same style as SosOfferRateLimiter. A refused attempt is not
 * recorded. Memory is bounded and limits reset on restart (a spam brake, not a security boundary).
 * Subclasses are the Spring beans: DirectMessageRateLimiter and CommunityThreadRateLimiter.
 */
public class CommunityRateLimiter {

    static final int MAX_KEYS = 10_000;

    private final Supplier<Instant> clock;
    private final int limit;
    private final Duration window;
    private final String tooMany;
    private final Map<Long, Deque<Instant>> hits = new HashMap<>();

    public CommunityRateLimiter(Supplier<Instant> clock, int limit, Duration window, String tooMany) {
        this.clock = clock;
        this.limit = limit;
        this.window = window;
        this.tooMany = tooMany;
    }

    // ===== IMPORTANT: rate limit, returns 429 when a user does this too often =====
    /** Records one action for the user, or throws a 429 ApiException when the limit is reached. */
    public void check(Long userId) {
        if (!tryAcquire(userId)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, tooMany);
        }
    }

    public synchronized boolean tryAcquire(Long userId) {
        Instant now = clock.get();
        Instant since = now.minus(window);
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
