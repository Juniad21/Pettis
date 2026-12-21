// Limits posts, comments and reports per user.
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
 * Hourly limits for Pet Posts (Module 2, Pronoy), in the same in-memory sliding-window style as NearbyRateLimiter:
 * at most {@link #POSTS_PER_HOUR} new posts, {@link #COMMENTS_PER_HOUR} comments and {@link #UPLOADS_PER_HOUR}
 * media uploads per user per hour. A refused attempt is not recorded, so waiting always helps. Memory is bounded and
 * limits reset on restart (a spam brake, not a security boundary).
 */
@Component
public class PostRateLimiter {

    public static final int POSTS_PER_HOUR = 10;
    public static final int COMMENTS_PER_HOUR = 60;
    public static final int UPLOADS_PER_HOUR = 60;
    public static final Duration WINDOW = Duration.ofHours(1);
    static final int MAX_KEYS = 10_000;

    public static final String TOO_MANY_POSTS = "You can share at most " + POSTS_PER_HOUR
            + " posts per hour. Please try again later.";
    public static final String TOO_MANY_COMMENTS = "You are commenting too quickly (at most " + COMMENTS_PER_HOUR
            + " comments per hour). Please try again later.";
    public static final String TOO_MANY_UPLOADS = "You can upload at most " + UPLOADS_PER_HOUR
            + " photos or videos per hour. Please try again later.";

    private final Window posts;
    private final Window comments;
    private final Window uploads;

    @Autowired
    public PostRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public PostRateLimiter(Supplier<Instant> clock) {
        this.posts = new Window(clock, POSTS_PER_HOUR);
        this.comments = new Window(clock, COMMENTS_PER_HOUR);
        this.uploads = new Window(clock, UPLOADS_PER_HOUR);
    }

    // ===== IMPORTANT: rate limit, returns 429 when a user does this too often =====
    /** Records one new post for the user, or throws a 429 ApiException when the limit is reached. */
    public void checkPost(Long userId) {
        check(posts, userId, TOO_MANY_POSTS);
    }

    public void checkComment(Long userId) {
        check(comments, userId, TOO_MANY_COMMENTS);
    }

    public void checkUpload(Long userId) {
        check(uploads, userId, TOO_MANY_UPLOADS);
    }

    private static void check(Window w, Long userId, String message) {
        if (!w.tryAcquire(userId)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, message);
        }
    }

    private static final class Window {
        private final Supplier<Instant> clock;
        private final int limit;
        private final Map<Long, Deque<Instant>> hits = new HashMap<>();

        Window(Supplier<Instant> clock, int limit) {
            this.clock = clock;
            this.limit = limit;
        }

        synchronized boolean tryAcquire(Long userId) {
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
}
