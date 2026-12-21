// Prepares photo matching for the demo lost reports.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.lostfound.match.LostPostReadRepository;
import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import com.pettis.lostfound.match.TraitService;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * Runs after the other demo seeders, only when app.seed.enabled=true. The demo reports have no photo, so their traits
 * come from their text and no AI is called. A report with a photo is left to the backfill job.
 */
@Component
public class DemoPetMatchSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoPetMatchSeeder.class);

    private final LostPostReadRepository lostPosts;
    private final TraitService traits;
    private final boolean enabled;

    public DemoPetMatchSeeder(LostPostReadRepository lostPosts, TraitService traits,
                              @Value("${app.seed.enabled:false}") boolean enabled) {
        this.lostPosts = lostPosts;
        this.traits = traits;
        this.enabled = enabled;
    }

    // ===== IMPORTANT: runs only when app.seed.enabled is true =====
    @Order(30)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            return;
        }
        try {
            int done = 0;
            for (PetReport post : lostPosts.findWithoutProfile(PetReportType.MISSING, PetReportStatus.OPEN,
                    SourceType.LOST_POST, PageRequest.of(0, 200))) {
                if (post.getPhotoUrl() == null || post.getPhotoUrl().isBlank()) {
                    traits.saveFromText(post);
                    done++;
                }
            }
            log.info("Demo data: photo matching prepared for {} lost reports", done);
        } catch (RuntimeException e) {
            log.warn("Demo data: photo matching was not prepared ({})", e.getClass().getSimpleName());
        }
    }
}
