// Limits blood, volunteer, rescue and foster actions per user.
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
 * In-memory sliding-window limits for blood donors, volunteers, rescue and foster care (Module 3, Pronoy), one window
 * per user and action. Same pattern as CareRateLimiter: callers check it LAST, after every validation, so a refused
 * or invalid request never uses up quota. Memory is bounded and limits reset on restart.
 */
@Component
public class RescueRateLimiter {

    public enum Action {
        BLOOD_REQUEST(10, Duration.ofDays(1), "You have posted too many blood requests today. Please try again later."),
        BLOOD_RESPONSE(20, Duration.ofHours(1), "You are responding too quickly. Please try again later."),
        BLOOD_INVITE(30, Duration.ofHours(1), "You have sent too many invitations. Please try again later."),
        VOLUNTEER_SCAN(20, Duration.ofHours(1), "You have scanned too many tags this hour. Please try again later."),
        NOTIFY_OWNER(10, Duration.ofHours(1), "You have sent too many messages to owners. Please try again later."),
        RESCUE_CASE(10, Duration.ofHours(1), "You have opened too many rescue cases. Please try again later."),
        RESCUE_UPDATE(60, Duration.ofHours(1), "You are posting updates too quickly. Please wait a moment."),
        STRAY_REPORT(5, Duration.ofDays(1), "You have reported 5 strays today. Please try again tomorrow."),
        FOSTER_REQUEST(10, Duration.ofDays(1), "You have posted too many foster requests today. Please try again later."),
        FOSTER_OFFER(20, Duration.ofHours(1), "You are sending offers too quickly. Please try again later.");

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
    public RescueRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public RescueRateLimiter(Supplier<Instant> clock) {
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
