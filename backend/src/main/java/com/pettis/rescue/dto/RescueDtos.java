// Shapes for volunteers, rescue and foster care.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.dto;

import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.model.Severity;
import com.pettis.rescue.model.FosterOfferStatus;
import com.pettis.rescue.model.FosterStatus;
import com.pettis.rescue.model.RescueResolution;
import com.pettis.rescue.model.RescueSource;
import com.pettis.rescue.model.RescueStatus;
import com.pettis.rescue.model.VolunteerSkill;
import com.pettis.rescue.model.VolunteerStatus;
import com.pettis.sos.model.SosUrgency;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Volunteers, rescue cases, foster care and owner privacy controls (Module 3, Pronoy). Request bodies are checked in
 * the services. No view carries an email; a volunteer's phone only appears where a case or foster match links them.
 */
public final class RescueDtos {
    private RescueDtos() {}

    public record Paged<T>(List<T> items, int page, int size, long totalElements, int totalPages) {}

    // ---------- volunteer profile ----------

    public record VolunteerProfileForm(String city, String area, Double latitude, Double longitude, Integer radiusKm,
                                       List<String> skills, Boolean hasVehicle, Boolean canFoster,
                                       Integer fosterCapacity, String bio, String phone) {}

    public record VolunteerProfileView(Long id, String fullName, String city, String area, Double latitude,
                                       Double longitude, int radiusKm, List<VolunteerSkill> skills,
                                       boolean hasVehicle, boolean canFoster, int fosterCapacity, String bio,
                                       String phone, VolunteerStatus status, int rescuesCompleted,
                                       int fostersCompleted, Instant createdAt) {}

    public record StatusRequest(String status) {}

    public record VolunteerStats(VolunteerStatus status, int rescuesCompleted, int fostersCompleted,
                                 long activeCases, int maxActiveCases, long openCases, long scans,
                                 long openFosterOffers) {}

    // ---------- SOS link ----------

    /** An OPEN SOS request as volunteers see it: approximate area only, rounded coordinates, first name. */
    public record SosBoardItem(Long sosId, String petName, String species, String breed, String assistanceType,
                               SosUrgency urgency, String description, String approxArea, Double latitude,
                               Double longitude, Double distanceKm, String ownerFirstName, Instant createdAt,
                               Long rescueCaseId) {}

    // ---------- QR scan ----------

    public record ScanRequest(String tagCode, Double latitude, Double longitude) {}

    public record AllergyItem(String title, Severity severity) {}

    public record RecordItem(String title, RecordType type, LocalDate recordDate) {}

    public record VaccineItem(String vaccineName, LocalDate vaccinatedOn, LocalDate nextDueOn, boolean overdue) {}

    /** vaccinationStatus is UP_TO_DATE, OVERDUE or NO_RECORDS. */
    public record MedicalSummary(List<AllergyItem> allergies, List<RecordItem> recentRecords,
                                 List<VaccineItem> vaccinations, String vaccinationStatus) {}

    /**
     * The public pet fields (the same ones the public scan page shows) plus, only with the owner's consent, a
     * medical summary.
     */
    public record RescueView(Long accessId, String name, String species, String breed, Integer ageYears,
                             String photoUrl, String tagCode, String ownerName, String ownerPhone, String careNotes,
                             boolean medicalShared, MedicalSummary medical, Instant scannedAt) {}

    public record NotifyOwnerRequest(String message, Double latitude, Double longitude) {}

    public record NotifyResult(boolean sent, String message) {}

    public record QrCaseRequest(String description, String condition, String address) {}

    // ---------- rescue cases ----------

    public record UpdateView(Long id, String authorName, String text, RescueStatus statusAfter, Instant createdAt) {}

    /**
     * volunteerPhone is the claimed volunteer's phone, shown to the reporter, SOS owner and pet owner only.
     * updates is the timeline (empty in board lists).
     */
    public record CaseView(Long id, RescueSource source, Long sosRequestId, Long petId, String petName,
                           String species, String description, SosUrgency condition, String photoUrl, String address,
                           Double latitude, Double longitude, Double distanceKm, RescueStatus status,
                           String claimedByName, boolean claimedByMe, String volunteerPhone, Instant claimedAt,
                           RescueResolution resolution, String reporterFirstName, boolean reportedByMe,
                           List<UpdateView> updates, Instant createdAt, Instant updatedAt) {}

    public record CaseUpdateRequest(String text, String statusAfter, String resolution) {}

    // ---------- owner privacy ----------

    public record ConsentView(Long petId, String petName, String species, String photoUrl, String tagCode,
                              boolean shareMedicalWithVolunteers, Instant updatedAt) {}

    public record ConsentRequest(Boolean share) {}

    public record AccessLogView(Long id, Long petId, String petName, String volunteerName, Instant createdAt,
                                boolean medicalShown, Double latitude, Double longitude) {}

    // ---------- foster care ----------

    public record FosterForm(String species, String animalDescription, String careNeeded, Integer estimatedDays,
                             String city, String area, Long rescueCaseId) {}

    public record FosterOfferForm(String message) {}

    /** volunteerPhone is set for the poster once this offer is accepted. */
    public record FosterOfferView(Long id, Long requestId, String volunteerName, String volunteerCity,
                                  int fostersCompleted, int fosterCapacity, String volunteerPhone, String message,
                                  FosterOfferStatus status, boolean mine, Instant createdAt) {}

    /**
     * offers holds every offer for the poster and only the caller's own offer for a volunteer. posterPhone is set
     * for the matched volunteer only.
     */
    public record FosterView(Long id, Long rescueCaseId, String species, String animalDescription, String careNeeded,
                             int estimatedDays, String city, String area, FosterStatus status, String posterFirstName,
                             boolean mine, String matchedVolunteerName, boolean matchedWithMe, String posterPhone,
                             int offerCount, List<FosterOfferView> offers, Instant createdAt, Instant updatedAt) {}
}
