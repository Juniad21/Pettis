// Vets, shops and groomers near a point, and saved places.
// Feature: Nearby Services.
package com.pettis.nearby.controller;

import com.pettis.auth.model.User;
import com.pettis.common.ratelimit.NearbyRateLimiter;
import com.pettis.nearby.dto.NearbyDtos.*;
import com.pettis.nearby.service.NearbyPlaceService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Nearby Services Map (Module 2, Anik). Login required on every endpoint. The Places key never leaves the server. */
@RestController
@RequestMapping("/api/nearby")
public class NearbyPlaceController {

    private final NearbyPlaceService nearby;
    private final NearbyRateLimiter rateLimiter;

    public NearbyPlaceController(NearbyPlaceService nearby, NearbyRateLimiter rateLimiter) {
        this.nearby = nearby;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping("/status")
    public NearbyStatusResponse status() {
        return nearby.status();
    }

    /** Rate limited per user (30 a minute) to protect the Google Places quota. */
    @GetMapping("/places")
    public NearbySearchResponse search(@AuthenticationPrincipal User user,
                                       @RequestParam(required = false) Double lat,
                                       @RequestParam(required = false) Double lng,
                                       @RequestParam(required = false) Double radiusKm,
                                       @RequestParam(required = false) String category,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(required = false) Boolean openNow,
                                       @RequestParam(required = false) Double minRating,
                                       @RequestParam(required = false) String sort) {
        rateLimiter.check(user.getId());
        return nearby.search(lat, lng, radiusKm, category, q, openNow, minRating, sort);
    }

    @GetMapping("/places/{placeId}")
    public NearbyPlaceItem details(@AuthenticationPrincipal User user, @PathVariable String placeId) {
        return nearby.details(user, placeId);
    }

    /** lat and lng are optional; with them each favorite gets a distance. */
    @GetMapping("/favorites")
    public List<NearbyFavoriteResponse> favorites(@AuthenticationPrincipal User user,
                                                  @RequestParam(required = false) Double lat,
                                                  @RequestParam(required = false) Double lng) {
        return nearby.favorites(user, lat, lng);
    }

    /** Idempotent: saving the same place again returns the existing favorite. */
    @PostMapping("/favorites")
    public NearbyFavoriteResponse addFavorite(@AuthenticationPrincipal User user,
                                              @Valid @RequestBody NearbyFavoriteRequest req) {
        return nearby.addFavorite(user, req);
    }

    /** Idempotent: removing a place that is not saved is fine. */
    @DeleteMapping("/favorites/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFavorite(@AuthenticationPrincipal User user, @PathVariable String placeId) {
        nearby.removeFavorite(user, placeId);
    }
}
