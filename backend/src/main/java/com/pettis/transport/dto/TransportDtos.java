// Shapes for ride requests.
// Feature: Pet Transport.
package com.pettis.transport.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Pet transportation requests (Module 3, Zarif). Bodies are checked field by field in TransportService. */
public final class TransportDtos {
    private TransportDtos() {}

    public record CreateTransportRequest(Long petId, String pickupAddress, Double pickupLat, Double pickupLng,
                                         String destinationAddress, Double destinationLat, Double destinationLng,
                                         Instant pickupTime, String vehiclePreference, Boolean needsCarrier,
                                         Boolean ownerRidesAlong, Double petWeightKg, String specialNeeds,
                                         BigDecimal budgetAmount, String contactPhone) {}

    public record AcceptTransportRequest(BigDecimal quotedPrice, String providerNote) {}

    public record TransportPetBrief(Long id, String name, String species, String breed, String photoUrl) {}

    public record TransportProviderBrief(Long id, String businessName, String city, String phone, String photoUrl,
                                         double averageRating, int ratingCount) {}

    /**
     * A request as its owner or its accepting provider sees it. myRole is OWNER or PROVIDER. contactPhone is always
     * there for the owner and only there for the provider who accepted.
     */
    public record TransportView(Long id, String status, String myRole, TransportPetBrief pet, String ownerName,
                                String pickupAddress, Double pickupLat, Double pickupLng, String destinationAddress,
                                Double destinationLat, Double destinationLng, Instant pickupTime,
                                String vehiclePreference, boolean needsCarrier, boolean ownerRidesAlong,
                                Double petWeightKg, String specialNeeds, BigDecimal budgetAmount,
                                String contactPhone, TransportProviderBrief acceptedBy, BigDecimal quotedPrice,
                                String providerNote, Instant createdAt, Instant updatedAt, boolean canCancel,
                                boolean canComplete) {}

    public record TransportPage(List<TransportView> items, int page, int size, long totalElements, int totalPages) {}

    /** An open request on the transport board. Never carries the owner's phone or email. */
    public record BoardItem(Long id, String petName, String petSpecies, Double petWeightKg, String pickupAddress,
                            String destinationAddress, Instant pickupTime, String vehiclePreference,
                            boolean needsCarrier, boolean ownerRidesAlong, String specialNeeds,
                            BigDecimal budgetAmount, String ownerName, Instant createdAt) {}

    public record BoardPage(List<BoardItem> items, int page, int size, long totalElements, int totalPages) {}
}
