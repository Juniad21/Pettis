// Find clinics, groomers and trainers.
// Feature: Services and Bookings.
package com.pettis.bookings.controller;

import com.pettis.bookings.dto.ServiceDtos.*;
import com.pettis.bookings.service.ServiceProviderService;
import org.springframework.web.bind.annotation.*;

/** Service discovery for pet owners: vet clinics, groomers and trainers (TRANSPORT providers are not listed). */
@RestController
@RequestMapping("/api/services")
public class ServiceDirectoryController {

    private final ServiceProviderService providers;

    public ServiceDirectoryController(ServiceProviderService providers) {
        this.providers = providers;
    }

    /** sort is rating (default), distance (needs lat and lng) or name. Never returns an email. */
    @GetMapping("/providers")
    public ProviderPage directory(@RequestParam(required = false) String type,
                                  @RequestParam(required = false) String city,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) Double maxDistanceKm,
                                  @RequestParam(required = false) Double lat,
                                  @RequestParam(required = false) Double lng,
                                  @RequestParam(required = false) String sort,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        return providers.directory(type, city, q, maxDistanceKm, lat, lng, sort, page, size);
    }

    /** Provider page with active offerings and the last 5 reviews. */
    @GetMapping("/providers/{id}")
    public ProviderDetail detail(@PathVariable Long id) {
        return providers.detail(id);
    }
}
