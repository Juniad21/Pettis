// Shapes for consultations.
// Feature: Tele-Vet.
package com.pettis.televet.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Tele-Vet consultations (Module 3). Bodies are checked field by field in ConsultationService. */
public final class ConsultationDtos {
    private ConsultationDtos() {}

    // ----- What the browser sends -----
    // MODIFY: add a new field at the end, e.g.  , Boolean urgent      Then use req.urgent() in ConsultationService.
    public record CreateConsultationRequest(Long vetId, Long petId, String concern, Instant preferredTime) {}

    public record DeclineRequest(String vetNote) {}

    public record CompleteRequest(String advice, LocalDate followUpDate, String meetingLink) {}

    public record MeetingLinkRequest(String meetingLink) {}

    public record RatingRequest(Integer stars, String review) {}

    public record SendMessageRequest(String body, String imageUrl) {}

    // ----- What the browser gets back -----
    // MODIFY: a new field also needs its value in toView, toMessage or list of ConsultationService, in the same order.
    public record PetBrief(Long id, String name, String species, String breed, Integer ageYears, String photoUrl) {}

    public record PersonBrief(Long id, String fullName) {}

    public record VetBrief(Long id, String fullName, String clinicName, String specialization, boolean verified) {}

    public record RatingView(int stars, String review, Instant createdAt) {}

    /** One row of GET /api/consultations. otherName is the vet for the owner and the owner for the vet. */
    public record ConsultationSummary(Long id, String status, Long petId, String petName, String petPhotoUrl,
                                      Long otherUserId, String otherName, String concern, Instant preferredTime,
                                      Instant createdAt, Instant updatedAt, long unreadCount) {}

    public record ConsultationPage(List<ConsultationSummary> items, int page, int size, long totalElements,
                                   int totalPages) {}

    /** myRole is OWNER or VET (the caller's side in this consultation). */
    public record ConsultationView(Long id, String status, String myRole, PetBrief pet, PersonBrief owner,
                                   VetBrief vet, String concern, Instant preferredTime, String vetNote,
                                   String advice, LocalDate followUpDate, String meetingLink, Instant createdAt,
                                   Instant updatedAt, Instant completedAt, long unreadCount, RatingView rating,
                                   boolean canRate) {}

    public record MessageView(Long id, Long senderId, String senderName, boolean mine, String body,
                              String imageUrl, Instant createdAt) {}

    public record ReadResult(Long lastReadId) {}

    public record HealthItem(Long id, String type, String title, LocalDate recordDate, String details,
                             String severity, String vetName, String clinicName, String diagnosis, String treatment,
                             String medication, LocalDate followUpDate) {}

    public record VaccineItem(Long id, String vaccineName, LocalDate vaccinatedOn, LocalDate nextDueOn,
                              String notes) {}

    /** Read-only pet health file for the assigned vet. */
    public record PetFile(PetBrief pet, String careNotes, List<HealthItem> healthRecords,
                          List<VaccineItem> vaccinations) {}
}
