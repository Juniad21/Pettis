// Limits new discussion threads per user.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** At most 5 new discussion threads per user per hour (across all communities). */
@Component
public class CommunityThreadRateLimiter extends CommunityRateLimiter {

    public static final int PER_HOUR = 5;
    public static final String TOO_MANY = "You have started " + PER_HOUR
            + " discussions in the last hour. Please wait a little before starting another one.";

    @Autowired
    public CommunityThreadRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public CommunityThreadRateLimiter(Supplier<Instant> clock) {
        super(clock, PER_HOUR, Duration.ofHours(1), TOO_MANY);
    }
}
