// Shapes for sightings and the pet's lost status.
// Feature: Lost and Found.
package com.pettis.lostfound.dto;

import com.pettis.lostfound.model.LostFoundResolvedReason;
import java.time.Instant;
import java.time.LocalDate;

/**
 * QR + Lost &amp; Found link. The sighting request is validated in LostFoundScanLinkService (not with @Valid) so
 * the honeypot can be checked first and a bot never learns anything from a validation error.
 */
public final class PetSightingDtos {
    private PetSightingDtos() {}

    // MODIFY: a new field also goes in PetSighting, in validate and submitSighting of LostFoundScanLinkService, and in
    //   LostFoundSightingSheet.js. The unit tests call new SightingRequest(...) too.
    /** "website" is a honeypot: hidden on the page, so a person leaves it empty. */
    public record SightingRequest(String message, String finderName, String finderPhone, String finderEmail,
                                  Double latitude, Double longitude, String locationText, String website) {}

    /**
     * What the public QR page may show about a missing report. Only the pet's name is returned when the pet is
     * not missing; the photo, description, date and area only while an OPEN missing report exists.
     */
    public record TagMissingStatus(boolean missing, Long reportId, String petName, String petPhotoUrl,
                                   String description, LocalDate missingSince, String lastSeenLocationText) {}

    public enum ActivityType { SCAN, SIGHTING, REPORT_CREATED, FOUND }

    /** One row of the owner's activity timeline. Fields that do not apply to the type are null. */
    public record ActivityEvent(ActivityType type, Instant at, String locationText, Double latitude,
                                Double longitude, String finderName, String finderPhone, String finderEmail,
                                String message, Boolean seenByOwner, LostFoundResolvedReason reason,
                                Long daysMissing) {}

    public record SightingAccepted(boolean ok) {}

    /** Result of a follow-up run: how many open missing reports were checked, reminded, skipped or failed. */
    public record FollowUpRunResult(int checked, int sent, int skipped, int failed, String message) {}
}
