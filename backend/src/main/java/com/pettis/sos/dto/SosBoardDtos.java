// Shapes for the board and offers.
// Feature: Emergency SOS.
package com.pettis.sos.dto;

import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Community SOS board DTOs. PRIVACY: SosBoardItem never carries the owner's phone, email, exact address, landmark,
 * contact name or exact coordinates. Only SosContactDetails does, and it is only filled for the owner and the
 * accepted responder (see SosBoardService.toBoardDetail).
 */
public final class SosBoardDtos {
    private SosBoardDtos() {}

    /**
     * One request as anyone on the board sees it. area is the approximate area (SosPrivacy.approximateArea) and
     * approxLatitude/approxLongitude are rounded to 2 decimals (about 1 km). offersCount counts PENDING and ACCEPTED
     * offers; offeredByMe is true when the viewer has one of those.
     */
    public record SosBoardItem(
            Long id, SosAssistanceType assistanceType, SosUrgency urgency, SosStatus status, String description,
            String petName, String species, String breed, Integer ageYears, String ownerFirstName, String area,
            Double approxLatitude, Double approxLongitude, Instant createdAt, long offersCount, boolean offeredByMe,
            boolean helpOnTheWay) {}

    public record SosBoardPage(List<SosBoardItem> items, int page, int size, long totalElements, int totalPages) {}

    /** The exact location and contact. Only for the owner and, while the request is ACKNOWLEDGED, the responder. */
    public record SosContactDetails(
            String incidentAddress, Double latitude, Double longitude, String landmark, String contactName,
            String contactPhone) {}

    /** An offer as the owner (and the helper who made it) sees it: the helper's first name only. */
    public record SosOfferView(
            Long id, String helperFirstName, String message, Integer etaMinutes, SosOfferStatus status,
            Instant createdAt) {}

    /**
     * GET /api/sos/board/{id}. viewerRole is OWNER, RESPONDER or VIEWER. myOffer is the viewer's latest offer on
     * this request (null if none). responderFirstName, responderMessage and responderEtaMinutes are only set for the
     * owner and the responder. contact is null unless the viewer is the owner, or the responder while the request is
     * ACKNOWLEDGED.
     */
    public record SosBoardDetail(
            SosBoardItem request, String viewerRole, boolean canOffer, SosOfferView myOffer,
            String responderFirstName, String responderMessage, Integer responderEtaMinutes, Instant acceptedAt,
            String thankYouNote, String firstAidTip, SosContactDetails contact) {}

    /** Body of POST /api/sos/{id}/offers. Both fields are optional. */
    public record CreateOfferRequest(
            @Size(max = 300, message = "Message must be at most 300 characters") String message,
            @Min(value = 1, message = "ETA must be between 1 and 600 minutes")
                    @Max(value = 600, message = "ETA must be between 1 and 600 minutes") Integer etaMinutes) {}

    /** One row of GET /api/sos/my-offers (and the answer to creating an offer). */
    public record MyOfferItem(SosOfferView offer, SosBoardItem request) {}

    /** Body of PATCH /api/sos/{id}/thank-you. Blank clears the note. */
    public record ThankYouRequest(
            @Size(max = 300, message = "Thank-you note must be at most 300 characters") String note) {}
}
