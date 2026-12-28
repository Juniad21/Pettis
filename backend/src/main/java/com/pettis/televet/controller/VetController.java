// The vet directory and a vet's own profile.
// Feature: Tele-Vet.
// FLOW: VetsPage.js, VetDetailPage.js, VetProfilePage.js -> this controller -> VetProfileService -> table vet_profiles.
package com.pettis.televet.controller;

import com.pettis.auth.model.User;
import com.pettis.televet.dto.VetDtos.*;
import com.pettis.televet.service.VetProfileService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Vet directory (any logged-in user) and the vet's own profile (vet accounts only; checked in the service). */
@RestController
@RequestMapping("/api")
public class VetController {

    private final VetProfileService vets;

    public VetController(VetProfileService vets) {
        this.vets = vets;
    }

    /** Sorted by rating, then number of ratings, then experience. Never returns email or phone. */
    @GetMapping("/vets")
    public VetPage directory(@RequestParam(required = false) String q,
                             @RequestParam(required = false) String specialization,
                             @RequestParam(required = false) Boolean availableOnly,
                             @RequestParam(required = false) Integer page,
                             @RequestParam(required = false) Integer size) {
        return vets.directory(q, specialization, availableOnly, page, size);
    }

    // One vet with the latest reviews (VetDetailPage.js)
    @GetMapping("/vets/{vetUserId}")
    public VetPublicProfile profile(@PathVariable Long vetUserId) {
        return vets.publicProfile(vetUserId);
    }

    // The vet's own profile: GET fills the form of VetProfilePage.js, PUT saves it
    @GetMapping("/vet/profile")
    public VetProfileView myProfile(@AuthenticationPrincipal User user) {
        return vets.myProfile(user);
    }

    @PutMapping("/vet/profile")
    public VetProfileView update(@AuthenticationPrincipal User user, @RequestBody VetProfileRequest req) {
        return vets.update(user, req);
    }
}
