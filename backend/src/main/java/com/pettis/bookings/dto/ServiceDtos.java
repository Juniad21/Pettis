// Shapes for providers, services and bookings.
// Feature: Services and Bookings.
package com.pettis.bookings.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Service discovery, provider profiles and bookings (Module 3, Zarif). Bodies are checked field by field. */
public final class ServiceDtos {
    private ServiceDtos() {}

    // ---------- directory ----------

    /** One card of GET /api/services/providers. Never carries the owner's email. distanceKm only with lat/lng. */
    public record ProviderCard(Long id, String businessName, String type, String city, String area, String photoUrl,
                               String openingHours, double averageRating, int ratingCount, BigDecimal fromPrice,
                               Double distanceKm) {}

    public record ProviderPage(List<ProviderCard> items, int page, int size, long totalElements, int totalPages) {}

    public record OfferingView(Long id, String name, String description, BigDecimal price, int durationMinutes,
                               boolean active) {}

    public record ReviewView(int stars, String comment, String ownerName, Instant createdAt) {}

    public record ProviderDetail(Long id, String businessName, String type, String description, String city,
                                 String area, String address, Double latitude, Double longitude, String phone,
                                 String photoUrl, String openingHours, boolean active, double averageRating,
                                 int ratingCount, List<OfferingView> offerings, List<ReviewView> reviews) {}

    // ---------- provider's own profile and offerings ----------

    public record ProviderProfileRequest(String businessName, String description, String city, String area,
                                         String address, Double latitude, Double longitude, String phone,
                                         String openingHours, Boolean active) {}

    public record ProviderProfileView(Long id, String type, String businessName, String description, String city,
                                      String area, String address, Double latitude, Double longitude, String phone,
                                      String photoUrl, String openingHours, boolean active, double averageRating,
                                      int ratingCount, long requestedBookings, long confirmedBookings,
                                      long activeOfferings) {}

    public record OfferingRequest(String name, String description, BigDecimal price, Integer durationMinutes,
                                  Boolean active) {}

    /** deleted is false when the offering had bookings and was only deactivated. */
    public record OfferingDeleteResult(Long id, boolean deleted, boolean deactivated) {}

    // ---------- bookings ----------

    public record CreateBookingRequest(Long providerId, Long offeringId, Long petId, Instant preferredTime,
                                       String notes) {}

    public record ConfirmBookingRequest(Instant confirmedTime, String providerNote) {}

    public record DeclineBookingRequest(String providerNote) {}

    public record ReviewRequest(Integer stars, String comment) {}

    public record BookingPetBrief(Long id, String name, String species, String photoUrl) {}

    public record BookingProviderBrief(Long id, String businessName, String type, String city, String address,
                                       String phone, String photoUrl) {}

    public record BookingOfferingBrief(Long id, String name, int durationMinutes, boolean active) {}

    public record BookingReview(int stars, String comment, Instant createdAt) {}

    /**
     * A booking as its owner or its provider sees it. myRole is OWNER or PROVIDER. ownerName is the owner's display
     * name (the provider never gets the owner's email). otherUserId is the person on the other side of the booking (the
     * provider for the owner, the owner for the provider), used by the Message button. The can* flags say which actions the caller may take now.
     */
    public record BookingView(Long id, String status, String myRole, BookingPetBrief pet,
                              BookingProviderBrief provider, BookingOfferingBrief offering, String ownerName,
                              Long otherUserId,
                              Instant preferredTime, Instant confirmedTime, String notes, String providerNote,
                              BigDecimal priceQuoted, Instant createdAt, Instant updatedAt, BookingReview review,
                              boolean canCancel, boolean canReview, boolean canConfirm, boolean canDecline,
                              boolean canComplete) {}

    public record BookingPage(List<BookingView> items, int page, int size, long totalElements, int totalPages) {}
}
