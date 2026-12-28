// Shapes for listings and requests.
// Feature: Pet Adoption.
package com.pettis.adoption.dto;

import java.time.Instant;
import java.util.List;

/** Pet Adoption (Module 3). Bodies are checked field by field in AdoptionService. */
public final class AdoptionDtos {
    // MODIFY: a new field goes at the end of ListingRequest (what we receive) and ListingView (what we send back),
    //   for example:  , String color      Then fill it in AdoptionService: applyFields and toView.
    private AdoptionDtos() {}

    /**
     * Body of POST and PUT /api/adoption/listings. Enum fields are strings so a bad value becomes a field error.
     * status is only read on PUT and may only be AVAILABLE or PENDING (on hold).
     */
    public record ListingRequest(Long petId, String name, String species, String breed, Integer ageMonths,
                                 String gender, String size, Boolean vaccinated, Boolean neutered,
                                 String description, String city, String area, String reason,
                                 List<String> photoUrls, String status) {}

    // The small card in lists. Filled in AdoptionService.toCard.
    public record ListingCard(Long id, String name, String species, String breed, Integer ageMonths,
                              String gender, String size, String city, String area, String status,
                              String firstPhotoUrl, Instant createdAt) {}

    public record ListingPage(List<ListingCard> items, int page, int size, long totalElements, int totalPages) {}

    /**
     * posterPhone is only filled for the poster and for a requester whose request was ACCEPTED. myRequest is the
     * caller's own request on this listing, if any.
     */
    public record ListingView(Long id, Long posterId, String posterName, String posterPhone, boolean mine,
                              Long petId, String name, String species, String breed, Integer ageMonths,
                              String gender, String size, boolean vaccinated, boolean neutered, String description,
                              String city, String area, String reason, List<String> photoUrls, String status,
                              Instant createdAt, Instant updatedAt, RequestView myRequest,
                              long pendingRequestCount) {}

    public record SendRequest(String message) {}

    public record RequestView(Long id, Long listingId, String listingName, Long requesterId, String requesterName,
                              String message, String status, Instant createdAt, Instant updatedAt) {}

    public record MyListing(ListingCard listing, long pendingRequests) {}

    public record MineResponse(List<MyListing> listings, List<RequestView> sentRequests) {}
}
