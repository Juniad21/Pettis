// Prepares traits for lost reports in the background.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every 15 minutes: up to 20 open lost reports without traits, so a photo search finds them ready. */
@Component
public class TraitBackfillJob {

    private static final Logger log = LoggerFactory.getLogger(TraitBackfillJob.class);
    static final int BATCH = 20;

    private final LostPostReadRepository lostPosts;
    private final TraitService traits;

    public TraitBackfillJob(LostPostReadRepository lostPosts, TraitService traits) {
        this.lostPosts = lostPosts;
        this.traits = traits;
    }

    // ===== IMPORTANT: scheduled job, every 15 minutes =====
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT15M")
    public void run() {
        try {
            int done = 0;
            for (PetReport post : lostPosts.findWithoutProfile(PetReportType.MISSING, PetReportStatus.OPEN,
                    SourceType.LOST_POST, PageRequest.of(0, BATCH))) {
                try {
                    traits.traitsForLostPost(post);
                    done++;
                } catch (RuntimeException e) {
                    log.warn("Traits of report {} failed: {}", post.getId(), e.getClass().getSimpleName());
                }
            }
            if (done > 0) {
                log.info("Pet Face Match: traits prepared for {} lost reports", done);
            }
        } catch (RuntimeException e) {
            log.warn("Pet Face Match backfill failed: {}", e.getClass().getSimpleName());
        }
    }
}
