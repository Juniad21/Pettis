// Limits direct messages per user.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** At most 30 direct messages per user per minute. */
@Component
public class DirectMessageRateLimiter extends CommunityRateLimiter {

    public static final int PER_MINUTE = 30;
    public static final String TOO_MANY = "You are sending messages too quickly (at most " + PER_MINUTE
            + " per minute). Please wait a moment and try again.";

    @Autowired
    public DirectMessageRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public DirectMessageRateLimiter(Supplier<Instant> clock) {
        super(clock, PER_MINUTE, Duration.ofMinutes(1), TOO_MANY);
    }
}
