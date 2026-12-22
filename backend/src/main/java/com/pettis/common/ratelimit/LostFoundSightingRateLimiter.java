// Limits public sighting messages per tag and visitor.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * In-memory sliding-window limit for public sightings (QR + Lost &amp; Found link): at most
 * {@link #PER_TAG_PER_CLIENT} per tag per client and {@link #PER_CLIENT} per client in one hour.
 * The client key is the salted IP hash, never the raw IP. Memory is bounded: old entries are pruned and the
 * map is cleared if it ever reaches {@link #MAX_KEYS} keys. Limits reset on restart, which is fine for a
 * spam brake (it is not a security boundary).
 */
public class LostFoundSightingRateLimiter {

    public static final int PER_TAG_PER_CLIENT = 5;
    public static final int PER_CLIENT = 20;
    public static final Duration WINDOW = Duration.ofHours(1);
    static final int MAX_KEYS = 10_000;

    public static final String TOO_MANY_FOR_TAG =
            "You have already sent several messages about this pet. Please wait a while, or call the owner.";
    public static final String TOO_MANY_FROM_CLIENT =
            "Too many messages from this device. Please wait a while before sending another one.";

    private final Supplier<Instant> clock;
    private final Map<String, Deque<Instant>> hits = new HashMap<>();

    public LostFoundSightingRateLimiter(Supplier<Instant> clock) {
        this.clock = clock;
    }

    // ===== IMPORTANT: rate limit, stops spam on the public form =====
    /**
     * Records one attempt and returns null when it is allowed, or the friendly message for a 429.
     * A refused attempt is not recorded, so waiting always helps.
     */
    public synchronized String tryAcquire(String clientKey, String tagCode) {
        Instant now = clock.get();
        Instant since = now.minus(WINDOW);
        if (hits.size() >= MAX_KEYS) {
            hits.values().forEach(d -> prune(d, since));
            hits.values().removeIf(Deque::isEmpty);
            if (hits.size() >= MAX_KEYS) {
                hits.clear();
            }
        }
        String clientOnly = "c|" + clientKey;
        String perTag = "t|" + clientKey + "|" + tagCode;
        Deque<Instant> client = hits.computeIfAbsent(clientOnly, k -> new ArrayDeque<>());
        Deque<Instant> tag = hits.computeIfAbsent(perTag, k -> new ArrayDeque<>());
        prune(client, since);
        prune(tag, since);
        if (tag.size() >= PER_TAG_PER_CLIENT) {
            return TOO_MANY_FOR_TAG;
        }
        if (client.size() >= PER_CLIENT) {
            return TOO_MANY_FROM_CLIENT;
        }
        client.addLast(now);
        tag.addLast(now);
        return null;
    }

    private static void prune(Deque<Instant> d, Instant since) {
        while (!d.isEmpty() && !d.peekFirst().isAfter(since)) {
            d.pollFirst();
        }
    }
}
