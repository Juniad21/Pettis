// A provider's own business page and price list.
// Feature: Services and Bookings.
package com.pettis.bookings.controller;

import com.pettis.auth.model.User;
import com.pettis.bookings.dto.ServiceDtos.*;
import com.pettis.bookings.service.ServiceProviderService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** A PROVIDER account's own business profile and offerings. Every endpoint is 403 for other accounts. */
@RestController
@RequestMapping("/api/provider")
public class ProviderController {

    private final ServiceProviderService providers;

    public ProviderController(ServiceProviderService providers) {
        this.providers = providers;
    }

    @GetMapping("/profile")
    public ProviderProfileView profile(@AuthenticationPrincipal User user) {
        return providers.myProfile(user);
    }

    @PutMapping("/profile")
    public ProviderProfileView update(@AuthenticationPrincipal User user, @RequestBody ProviderProfileRequest req) {
        return providers.update(user, req);
    }

    @PostMapping(value = "/photo", consumes = "multipart/form-data")
    public ProviderProfileView photo(@AuthenticationPrincipal User user,
                                     @RequestParam(value = "file", required = false) MultipartFile file) {
        return providers.uploadPhoto(user, file);
    }

    @GetMapping("/offerings")
    public List<OfferingView> offerings(@AuthenticationPrincipal User user) {
        return providers.myOfferings(user);
    }

    @PostMapping("/offerings")
    @ResponseStatus(HttpStatus.CREATED)
    public OfferingView create(@AuthenticationPrincipal User user, @RequestBody OfferingRequest req) {
        return providers.createOffering(user, req);
    }

    @PutMapping("/offerings/{id}")
    public OfferingView update(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestBody OfferingRequest req) {
        return providers.updateOffering(user, id, req);
    }

    /** Deletes the offering, or deactivates it when bookings reference it. */
    @DeleteMapping("/offerings/{id}")
    public OfferingDeleteResult delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return providers.deleteOffering(user, id);
    }
}
