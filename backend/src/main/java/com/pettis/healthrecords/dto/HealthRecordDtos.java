// Shapes for health records and the summary.
// Feature: Health Records.
package com.pettis.healthrecords.dto;

import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.model.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class HealthRecordDtos {
    private HealthRecordDtos() {}

    /** Size limits match the column lengths in HealthRecord. Cross-field rules live in HealthRecordService. */
    public record HealthRecordRequest(
            @NotNull(message = "Please choose a pet") Long petId,
            @NotNull(message = "Please choose a record type") RecordType type,
            @NotBlank(message = "Title is required")
                    @Size(max = 120, message = "Title must be at most 120 characters") String title,
            @NotNull(message = "Record date is required") LocalDate recordDate,
            @Size(max = 4000, message = "Details must be at most 4000 characters") String details,
            Severity severity,
            @Size(max = 100, message = "Vet name must be at most 100 characters") String vetName,
            @Size(max = 120, message = "Clinic name must be at most 120 characters") String clinicName,
            @Size(max = 500, message = "Diagnosis must be at most 500 characters") String diagnosis,
            @Size(max = 500, message = "Treatment must be at most 500 characters") String treatment,
            @Size(max = 300, message = "Medication must be at most 300 characters") String medication,
            LocalDate followUpDate,
            @Size(max = 600, message = "Attachment link is too long") String attachmentUrl) {}

    /**
     * daysUntilFollowUp is null without a follow-up date and negative when it has passed.
     * followUpDone is never null (a missing value in the database counts as false).
     */
    public record HealthRecordResponse(
            Long id, Long petId, String petName, String petPhotoUrl, RecordType type, String title,
            LocalDate recordDate, String details, Severity severity, String vetName, String clinicName,
            String diagnosis, String treatment, String medication, LocalDate followUpDate,
            Long daysUntilFollowUp, boolean followUpDone, String attachmentUrl, Instant createdAt,
            Instant updatedAt) {}

    /** Body of PATCH /api/health-records/{id}/follow-up-done. */
    public record FollowUpDoneRequest(@NotNull(message = "done is required") Boolean done) {}

    public record AllergyItem(Long id, Long petId, String petName, String title, Severity severity) {}

    /**
     * petId is null for the all-pets summary. countsByType always has all four types.
     * lastVetVisit is the newest VET_VISIT recordDate; nextFollowUp is the earliest followUpDate today or later
     * that is not marked done.
     */
    public record HealthSummaryResponse(
            Long petId, List<AllergyItem> allergies, Map<RecordType, Long> countsByType, long totalRecords,
            LocalDate lastVetVisit, LocalDate nextFollowUp) {}
}
