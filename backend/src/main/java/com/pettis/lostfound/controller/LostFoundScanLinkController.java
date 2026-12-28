// Connects tag scans and lost reports for the owner.
// Feature: Lost and Found.
// FLOW: LostFoundActivityTab.js, LostFoundPetStatus.js, PetLostStatusPage.js -> this controller -> LostFoundScanLinkService.
package com.pettis.lostfound.controller;

import com.pettis.auth.model.User;
import com.pettis.lostfound.dto.PetSightingDtos.ActivityEvent;
import com.pettis.lostfound.dto.PetSightingDtos.FollowUpRunResult;
import com.pettis.lostfound.service.LostFoundFollowUpScheduler;
import com.pettis.lostfound.service.LostFoundScanLinkService;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** QR + Lost &amp; Found link, owner side. Login required (SecurityConfig: anyRequest().authenticated()). */
@RestController
@RequestMapping("/api/lost-found")
public class LostFoundScanLinkController {

    private final LostFoundScanLinkService link;
    private final LostFoundFollowUpScheduler followUp;

    public LostFoundScanLinkController(LostFoundScanLinkService link, LostFoundFollowUpScheduler followUp) {
        this.link = link;
        this.followUp = followUp;
    }

    /** Timeline of one of the user's own reports (someone else's: 404). Marks finder messages as seen. */
    @GetMapping("/reports/{id}/activity")
    public List<ActivityEvent> activity(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return link.activity(id, user);
    }

    /** Ids of the user's pets with an OPEN missing report (for the MISSING badge). */
    @GetMapping("/pets/missing-ids")
    public List<Long> missingPetIds(@AuthenticationPrincipal User user) {
        return link.missingPetIds(user);
    }

    /** {"reportId": n} for the user's own pet with an OPEN missing report (the MISSING badge links here). */
    @GetMapping("/pets/{petId}/open-missing-report")
    public Map<String, Long> openMissingReport(@AuthenticationPrincipal User user, @PathVariable Long petId) {
        return Map.of("reportId", link.openMissingReportId(user, petId));
    }

    /** Runs the follow-up check for the user's own reports; with ?reportId= sends that report's reminder now. */
    @PostMapping("/follow-up/run")
    public FollowUpRunResult runFollowUp(@AuthenticationPrincipal User user,
                                         @RequestParam(required = false) Long reportId) {
        return followUp.runForUser(user, reportId);
    }
}
