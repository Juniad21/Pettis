// Limits photo searches and messages to owners, per user.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import com.pettis.common.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * In-memory sliding-window limits for Pet Face Match, the same way as CareRateLimiter. Callers check it LAST, so a
 * refused or invalid request never uses quota. Limits reset on restart.
 */
@Component
public class PetMatchRateLimiter {

    public enum Action {
        PHOTO_SEARCH(10, Duration.ofHours(1), "You have searched with 10 photos this hour. Please try again later."),
        NOTIFY_OWNER(5, Duration.ofDays(1), "You have told 5 owners today. Please try again tomorrow.");

        final int limit;
        final Duration window;
        final String message;

        Action(int limit, Duration window, String message) {
            this.limit = limit;
            this.window = window;
            this.message = message;
        }
    }

    static final int MAX_KEYS = 20_000;

    private record Key(Action action, Long userId) {}

    private final Map<Key, Deque<Instant>> hits = new HashMap<>();

    // ===== IMPORTANT: rate limit, returns 429 when a user does this too often =====
    /** Records one use, or throws a 429 when the limit is reached (a refusal is not recorded). */
    public synchronized void check(Action action, Long userId) {
        Instant now = Instant.now();
        if (hits.size() >= MAX_KEYS) {
            hits.forEach((k, d) -> prune(d, now.minus(k.action().window)));
            hits.values().removeIf(Deque::isEmpty);
            if (hits.size() >= MAX_KEYS) {
                hits.clear();
            }
        }
        Deque<Instant> d = hits.computeIfAbsent(new Key(action, userId), k -> new ArrayDeque<>());
        prune(d, now.minus(action.window));
        if (d.size() >= action.limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, action.message);
        }
        d.addLast(now);
    }

    private static void prune(Deque<Instant> d, Instant since) {
        while (!d.isEmpty() && !d.peekFirst().isAfter(since)) {
            d.pollFirst();
        }
    }
}
