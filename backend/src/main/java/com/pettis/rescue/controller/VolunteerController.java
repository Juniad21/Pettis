// Volunteer profile, tag scan and rescue cases.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.controller;

import com.pettis.auth.model.User;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.service.RescueCaseService;
import com.pettis.rescue.service.VolunteerService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Volunteer side (Module 3): profile, SOS board link, QR tag scans and the rescue case workflow. VOLUNTEER only. */
@RestController
@RequestMapping("/api/volunteer")
public class VolunteerController {

    private final VolunteerService volunteers;
    private final RescueCaseService cases;

    public VolunteerController(VolunteerService volunteers, RescueCaseService cases) {
        this.volunteers = volunteers;
        this.cases = cases;
    }

    @GetMapping("/profile")
    public VolunteerProfileView profile(@AuthenticationPrincipal User user) {
        return volunteers.profile(user);
    }

    @PutMapping("/profile")
    public VolunteerProfileView updateProfile(@AuthenticationPrincipal User user,
                                              @RequestBody VolunteerProfileForm req) {
        return volunteers.updateProfile(user, req);
    }

    @PatchMapping("/status")
    public VolunteerProfileView status(@AuthenticationPrincipal User user, @RequestBody StatusRequest req) {
        return volunteers.setStatus(user, req);
    }

    @GetMapping("/stats")
    public VolunteerStats stats(@AuthenticationPrincipal User user) {
        return volunteers.stats(user);
    }

    // ---------- SOS link (read-only) ----------

    @GetMapping("/sos-board")
    public Paged<SosBoardItem> sosBoard(@AuthenticationPrincipal User user,
                                        @RequestParam(required = false) Double lat,
                                        @RequestParam(required = false) Double lng,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size) {
        return volunteers.sosBoard(user, lat, lng, page, size);
    }

    @PostMapping("/sos/{sosId}/case")
    @ResponseStatus(HttpStatus.CREATED)
    public CaseView caseFromSos(@AuthenticationPrincipal User user, @PathVariable Long sosId) {
        return cases.createFromSos(user, sosId);
    }

    // ---------- QR scan ----------

    @PostMapping("/scan")
    public RescueView scan(@AuthenticationPrincipal User user, @RequestBody ScanRequest req,
                           @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return volunteers.scan(user, req, userAgent);
    }

    @PostMapping("/scan/{accessId}/notify-owner")
    public NotifyResult notifyOwner(@AuthenticationPrincipal User user, @PathVariable Long accessId,
                                    @RequestBody NotifyOwnerRequest req) {
        return volunteers.notifyOwner(user, accessId, req);
    }

    @PostMapping("/scan/{accessId}/case")
    @ResponseStatus(HttpStatus.CREATED)
    public CaseView caseFromScan(@AuthenticationPrincipal User user, @PathVariable Long accessId,
                                 @RequestBody(required = false) QrCaseRequest req) {
        return cases.createFromScan(user, accessId, req);
    }

    // ---------- cases ----------

    @GetMapping("/cases")
    public Paged<CaseView> cases(@AuthenticationPrincipal User user,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) String city,
                                 @RequestParam(required = false) String source,
                                 @RequestParam(required = false) Boolean mine,
                                 @RequestParam(required = false) Double lat,
                                 @RequestParam(required = false) Double lng,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer size) {
        return cases.board(user, status, city, source, mine, lat, lng, page, size);
    }

    @GetMapping("/cases/{id}")
    public CaseView getCase(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return cases.getForVolunteer(user, id);
    }

    @PostMapping("/cases/{id}/claim")
    public CaseView claim(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return cases.claim(user, id);
    }

    @PostMapping("/cases/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    public CaseView postUpdate(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestBody CaseUpdateRequest req) {
        return cases.postUpdate(user, id, req);
    }

    @PostMapping("/cases/{id}/release")
    public CaseView release(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return cases.release(user, id);
    }
}
