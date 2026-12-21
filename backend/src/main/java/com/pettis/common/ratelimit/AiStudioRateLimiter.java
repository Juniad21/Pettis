// Limits AI pictures per user and day.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import com.pettis.common.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * In-memory hourly and daily (rolling 24 h) limits on AI Pet Studio generations, per user. Callers check it LAST,
 * after every validation, so a refused or invalid request never uses quota. A generation that failed for a temporary
 * reason on Google's side is given back with {@link #release}. Limits reset on restart (a cost brake, not a security
 * boundary).
 */
@Component
public class AiStudioRateLimiter {

    static final Duration HOUR = Duration.ofHours(1);
    static final Duration DAY = Duration.ofHours(24);
    static final int MAX_KEYS = 20_000;

    /** Remaining generations and, when none are left, how long to wait. */
    public record Quota(int hourlyLimit, int hourlyRemaining, int dailyLimit, int dailyRemaining,
                        long retryAfterSeconds) {}

    private final int hourlyLimit;
    private final int dailyLimit;
    private final Supplier<Instant> clock;
    private final Map<Long, Deque<Instant>> hits = new HashMap<>();

    @Autowired
    public AiStudioRateLimiter(@Value("${app.ai-studio.hourly-limit:5}") int hourlyLimit,
                               @Value("${app.ai-studio.daily-limit:15}") int dailyLimit) {
        this(hourlyLimit, dailyLimit, Instant::now);
    }

    /** For tests. */
    public AiStudioRateLimiter(int hourlyLimit, int dailyLimit, Supplier<Instant> clock) {
        this.hourlyLimit = Math.max(1, hourlyLimit);
        this.dailyLimit = Math.max(1, dailyLimit);
        this.clock = clock;
    }

    public synchronized Quota quota(Long userId) {
        Instant now = clock.get();
        Deque<Instant> d = hits.get(userId);
        if (d != null) {
            prune(d, now.minus(DAY));
        }
        return quotaOf(d, now);
    }

    // ===== IMPORTANT: rate limit, protects the paid AI image service =====
    /** Records one generation and returns its timestamp, or throws 429 with how long to wait (not recorded). */
    public synchronized Instant acquire(Long userId) {
        Instant now = clock.get();
        if (hits.size() >= MAX_KEYS) {
            hits.values().forEach(d -> prune(d, now.minus(DAY)));
            hits.values().removeIf(Deque::isEmpty);
            if (hits.size() >= MAX_KEYS) {
                hits.clear();
            }
        }
        Deque<Instant> d = hits.computeIfAbsent(userId, k -> new ArrayDeque<>());
        prune(d, now.minus(DAY));
        Quota q = quotaOf(d, now);
        if (q.hourlyRemaining() <= 0 || q.dailyRemaining() <= 0) {
            boolean daily = q.dailyRemaining() <= 0;
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "You have reached your " + (daily ? "daily" : "hourly") + " limit of "
                            + (daily ? dailyLimit : hourlyLimit) + " pictures. Please try again in "
                            + waitText(q.retryAfterSeconds()) + ".");
        }
        d.addLast(now);
        return now;
    }

    /** Gives back one generation recorded at the instant (the call failed for a temporary reason). */
    public synchronized void release(Long userId, Instant at) {
        Deque<Instant> d = hits.get(userId);
        if (d == null) {
            return;
        }
        Iterator<Instant> it = d.descendingIterator();
        while (it.hasNext()) {
            if (it.next().equals(at)) {
                it.remove();
                return;
            }
        }
    }

    private Quota quotaOf(Deque<Instant> d, Instant now) {
        int daily = d == null ? 0 : d.size();
        int hourly = 0;
        Instant oldestInHour = null;
        if (d != null) {
            Instant hourAgo = now.minus(HOUR);
            for (Instant t : d) {
                if (t.isAfter(hourAgo)) {
                    hourly++;
                    if (oldestInHour == null) {
                        oldestInHour = t;
                    }
                }
            }
        }
        int hourlyRemaining = Math.max(0, hourlyLimit - hourly);
        int dailyRemaining = Math.max(0, dailyLimit - daily);
        long wait = 0;
        if (dailyRemaining == 0 && d != null && !d.isEmpty()) {
            // the oldest entries must leave the 24 h window until one slot frees up
            int toFree = daily - dailyLimit + 1;
            Instant freeing = d.stream().skip(Math.max(0, toFree - 1)).findFirst().orElse(now);
            wait = Math.max(wait, Duration.between(now, freeing.plus(DAY)).getSeconds() + 1);
        }
        if (hourlyRemaining == 0 && oldestInHour != null) {
            wait = Math.max(wait, Duration.between(now, oldestInHour.plus(HOUR)).getSeconds() + 1);
        }
        return new Quota(hourlyLimit, hourlyRemaining, dailyLimit, dailyRemaining, Math.max(0, wait));
    }

    static String waitText(long seconds) {
        if (seconds <= 60) {
            return "a minute";
        }
        long minutes = (seconds + 59) / 60;
        if (minutes < 60) {
            return minutes + " minutes";
        }
        long hours = minutes / 60;
        long rest = minutes % 60;
        return hours + (hours == 1 ? " hour" : " hours") + (rest > 0 ? " " + rest + " min" : "");
    }

    private static void prune(Deque<Instant> d, Instant since) {
        while (!d.isEmpty() && !d.peekFirst().isAfter(since)) {
            d.pollFirst();
        }
    }
}
