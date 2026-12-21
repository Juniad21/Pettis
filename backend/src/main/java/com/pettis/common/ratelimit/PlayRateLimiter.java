// Limits game and challenge actions per user.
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
 * In-memory sliding-window limits for Play & Challenges (Module 3, Moune), one window per user and action. Callers
 * check it LAST, after every validation, so a refused or invalid request never uses quota. Memory is bounded and
 * limits reset on restart (an abuse brake, not a security boundary).
 */
@Component
public class PlayRateLimiter {

    public enum Action {
        TRIVIA_START(20, Duration.ofHours(24),
                "You have played 20 trivia games today. Please come back tomorrow."),
        MEMORY_START(20, Duration.ofHours(24),
                "You have played 20 memory games today. Please come back tomorrow."),
        CHALLENGE_CHECKIN(30, Duration.ofHours(1),
                "You are checking in too quickly. Please wait a moment.");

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

    private final Supplier<Instant> clock;
    private final Map<Key, Deque<Instant>> hits = new HashMap<>();

    @Autowired
    public PlayRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public PlayRateLimiter(Supplier<Instant> clock) {
        this.clock = clock;
    }

    // ===== IMPORTANT: rate limit, returns 429 when a user does this too often =====
    /** Records one use, or throws a 429 ApiException when the limit is reached (a refusal is not recorded). */
    public void check(Action action, Long userId) {
        if (!tryAcquire(action, userId)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, action.message);
        }
    }

    public synchronized boolean tryAcquire(Action action, Long userId) {
        Instant now = clock.get();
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
