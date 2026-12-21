// Shapes for donors and blood requests.
// Feature: Blood Donors.
package com.pettis.blooddonors.dto;

import com.pettis.blooddonors.model.BloodRequestStatus;
import com.pettis.blooddonors.model.BloodResponseStatus;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.model.BloodUrgency;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Pet blood-donor registry (Module 3, Pronoy). Request bodies are checked in the services (field errors in the
 * shared {"message", "fieldErrors"} format). No view ever carries an email, and other people's coordinates are
 * rounded to 2 decimals.
 */
public final class BloodDtos {
    private BloodDtos() {}

    public record EligibilityView(boolean eligible, List<String> reasons, LocalDate nextEligibleDate) {}

    public record DonorRequest(Long petId, String bloodType, Double weightKg, Integer ageYears,
                               Boolean vaccinationUpToDate, Boolean healthyNoMedication, LocalDate lastDonationDate,
                               String city, String area, Double lat, Double lng, String notes) {}

    public record AvailabilityRequest(Boolean available) {}

    public record DonatedRequest(LocalDate date) {}

    /** The owner's own donor profile. availableNow is false while the switch is off or the cooldown runs. */
    public record DonorView(Long id, Long petId, String petName, String photoUrl, BloodSpecies species,
                            String bloodType, Double weightKg, Integer ageYears, boolean vaccinationUpToDate,
                            boolean healthyNoMedication, LocalDate lastDonationDate, String city, String area,
                            Double latitude, Double longitude, boolean available, boolean availableNow,
                            String notes, EligibilityView eligibility, Instant createdAt) {}

    /** A search result: no owner contact details, the area instead of an address, rounded coordinates. */
    public record DonorCard(Long id, String petName, String photoUrl, BloodSpecies species, String bloodType,
                            Double weightKg, Integer ageYears, String city, String area, Double latitude,
                            Double longitude, Double distanceKm, EligibilityView eligibility,
                            boolean needsCrossMatch, String ownerFirstName) {}

    public record DonorPage(List<DonorCard> items, int page, int size, long totalElements, int totalPages,
                            boolean needsCrossMatch) {}

    public record BloodRequestForm(Long patientPetId, String species, String bloodTypeNeeded, String urgency,
                                   String clinicName, String city, String area, Double lat, Double lng,
                                   Instant neededBy, Integer unitsNeeded, String contactPhone, String note) {}

    public record ResponseView(Long id, Long requestId, Long donorProfileId, String petName, String photoUrl,
                               BloodSpecies species, String bloodType, Double weightKg, Integer ageYears,
                               String donorCity, String donorArea, EligibilityView eligibility, String message,
                               BloodResponseStatus status, boolean invited, boolean confirmedByDonor,
                               Instant createdAt) {}

    /**
     * contactPhone is set only for the requester and for donors whose response was accepted. responses is filled
     * for the requester; myResponses holds the caller's own donor responses on this request.
     */
    public record RequestView(Long id, Long patientPetId, BloodSpecies species, String bloodTypeNeeded,
                              BloodUrgency urgency, String clinicName, String city, String area, Double latitude,
                              Double longitude, Instant neededBy, int unitsNeeded, String contactPhone, String note,
                              BloodRequestStatus status, boolean mine, String requesterFirstName,
                              int responseCount, List<ResponseView> responses, List<ResponseView> myResponses,
                              Instant createdAt, Instant updatedAt) {}

    public record RequestPage(List<RequestView> items, int page, int size, long totalElements, int totalPages) {}

    public record RespondRequest(Long donorProfileId, String message) {}

    public record InviteRequest(Long requestId) {}

    /** One of my donor pets' responses or invitations, with the request it belongs to. */
    public record MyResponseView(ResponseView response, RequestView request) {}
}
