// An owner's rescue reports and privacy choices.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.controller;

import com.pettis.auth.model.User;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.service.RescueCaseService;
import com.pettis.rescue.service.RescuePrivacyService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Owner side of rescue (Module 3): stray reports, my rescue cases and the privacy controls for tag scans. */
@RestController
@RequestMapping("/api/rescue")
public class RescueController {

    private final RescueCaseService cases;
    private final RescuePrivacyService privacy;

    public RescueController(RescueCaseService cases, RescuePrivacyService privacy) {
        this.cases = cases;
        this.privacy = privacy;
    }

    @PostMapping(value = "/stray", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public CaseView reportStray(@AuthenticationPrincipal User user,
                                @RequestParam(required = false) String species,
                                @RequestParam(required = false) String description,
                                @RequestParam(required = false) String condition,
                                @RequestParam(required = false) String address,
                                @RequestParam(required = false) Double latitude,
                                @RequestParam(required = false) Double longitude,
                                @RequestParam(value = "photo", required = false) MultipartFile photo) {
        return cases.reportStray(user, species, description, condition, address, latitude, longitude, photo);
    }

    @GetMapping("/cases/mine")
    public Paged<CaseView> myCases(@AuthenticationPrincipal User user,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer size) {
        return cases.mine(user, page, size);
    }

    @GetMapping("/cases/{id}")
    public CaseView getCase(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return cases.getForStakeholder(user, id);
    }

    @GetMapping("/consents")
    public List<ConsentView> consents(@AuthenticationPrincipal User user) {
        return privacy.list(user);
    }

    @PatchMapping("/consents/{petId}")
    public ConsentView updateConsent(@AuthenticationPrincipal User user, @PathVariable Long petId,
                                     @RequestBody ConsentRequest req) {
        return privacy.update(user, petId, req);
    }

    @GetMapping("/access-log")
    public Paged<AccessLogView> accessLog(@AuthenticationPrincipal User user,
                                          @RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer size) {
        return privacy.accessLog(user, page, size);
    }
}
