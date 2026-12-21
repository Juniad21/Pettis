// Limits chat photo and video uploads per user.
// Feature: Shared code.
package com.pettis.common.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** At most 20 chat photo or video uploads per user per 10 minutes. */
@Component
public class ChatUploadRateLimiter extends CommunityRateLimiter {

    public static final int PER_WINDOW = 20;
    public static final String TOO_MANY = "You have uploaded a lot of files in the last few minutes. "
            + "Please wait a little before sending more photos or videos.";

    @Autowired
    public ChatUploadRateLimiter() {
        this(Instant::now);
    }

    /** For tests. */
    public ChatUploadRateLimiter(Supplier<Instant> clock) {
        super(clock, PER_WINDOW, Duration.ofMinutes(10), TOO_MANY);
    }
}
