// Shapes for an owner's SOS requests.
// Feature: Emergency SOS.
package com.pettis.sos.dto;

import com.pettis.sos.dto.SosBoardDtos.SosOfferView;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class SosDtos {
    private SosDtos() {}

    /** Digits, spaces and + - ( ) . only, 6 to 30 characters. SosService also checks there are at least 6 digits. */
    public static final String PHONE_REGEX = "^[0-9+()\\-\\s.]*$";

    /**
     * Size limits match the column lengths in SosRequest. urgency is optional (a default per assistance type is
     * used) and so is contactName (defaults to the owner's name). Latitude and longitude come as a pair.
     */
    public record CreateSosRequest(
            @NotNull(message = "Please choose a pet") Long petId,
            @NotNull(message = "Please choose the type of help needed") SosAssistanceType assistanceType,
            SosUrgency urgency,
            @NotBlank(message = "Please describe what happened")
                    @Size(max = 1000, message = "Description must be at most 1000 characters") String description,
            @NotBlank(message = "Incident address is required")
                    @Size(max = 300, message = "Address must be at most 300 characters") String incidentAddress,
            @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
                    @DecimalMax(value = "90", message = "Latitude must be between -90 and 90") Double latitude,
            @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
                    @DecimalMax(value = "180", message = "Longitude must be between -180 and 180") Double longitude,
            @Size(max = 150, message = "Landmark must be at most 150 characters") String landmark,
            @NotBlank(message = "Contact phone is required")
                    @Size(min = 6, max = 30, message = "Enter a valid phone number")
                    @Pattern(regexp = PHONE_REGEX, message = "Phone may contain only digits, spaces, + - ( )")
                    String contactPhone,
            @Size(max = 100, message = "Contact name must be at most 100 characters") String contactName) {}

    /** Same as CreateSosRequest without the pet (the pet snapshot is fixed at submit time). Only while OPEN. */
    public record UpdateSosRequest(
            @NotNull(message = "Please choose the type of help needed") SosAssistanceType assistanceType,
            SosUrgency urgency,
            @NotBlank(message = "Please describe what happened")
                    @Size(max = 1000, message = "Description must be at most 1000 characters") String description,
            @NotBlank(message = "Incident address is required")
                    @Size(max = 300, message = "Address must be at most 300 characters") String incidentAddress,
            @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
                    @DecimalMax(value = "90", message = "Latitude must be between -90 and 90") Double latitude,
            @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
                    @DecimalMax(value = "180", message = "Longitude must be between -180 and 180") Double longitude,
            @Size(max = 150, message = "Landmark must be at most 150 characters") String landmark,
            @NotBlank(message = "Contact phone is required")
                    @Size(min = 6, max = 30, message = "Enter a valid phone number")
                    @Pattern(regexp = PHONE_REGEX, message = "Phone may contain only digits, spaces, + - ( )")
                    String contactPhone,
            @Size(max = 100, message = "Contact name must be at most 100 characters") String contactName) {}

    /** Body of PATCH /api/sos/{id}/status. responderNote is kept as it was when left out. */
    public record SosStatusUpdateRequest(
            @NotNull(message = "Please choose a status") SosStatus status,
            @Size(max = 500, message = "Note must be at most 500 characters") String responderNote) {}

    /**
     * petName, species, breed and ageYears are the snapshot taken at submit time; petPhotoUrl is the pet's current
     * photo. firstAidTip is general guidance for the assistance type, not a diagnosis. allowedNextStatuses lists
     * the statuses PATCH /status accepts now; editable and deletable tell the UI which buttons to show.
     * <p>
     * Community board fields (added later, all additive): publicArea is what the board shows instead of the
     * address; offers is the full list of offers on single-request answers and null in the list; pendingOffersCount
     * is always set; responderFirstName, acceptedOffer and acceptedAt describe the accepted helper; canAcceptOffers
     * is true while there is no responder and the request is OPEN or ACKNOWLEDGED; thankYouNote is set after
     * RESOLVED.
     */
    public record SosResponse(
            Long id, Long petId, String petName, String species, String breed, Integer ageYears,
            String petPhotoUrl, SosAssistanceType assistanceType, SosUrgency urgency, SosStatus status,
            String description, String incidentAddress, Double latitude, Double longitude, String landmark,
            String contactPhone, String contactName, String responderNote, String firstAidTip,
            List<SosStatus> allowedNextStatuses, boolean editable, boolean deletable, Instant createdAt,
            Instant updatedAt, Instant resolvedAt, String publicArea, List<SosOfferView> offers,
            long pendingOffersCount, String responderFirstName, SosOfferView acceptedOffer, Instant acceptedAt,
            boolean canAcceptOffers, String thankYouNote) {}

    /**
     * Both maps always have every enum value (0 when none). active = OPEN + ACKNOWLEDGED; canCreate is false once
     * active reaches maxActive.
     */
    public record SosSummaryResponse(
            long total, long active, int maxActive, boolean canCreate, Map<SosStatus, Long> countsByStatus,
            Map<SosAssistanceType, Long> countsByAssistanceType) {}
}
