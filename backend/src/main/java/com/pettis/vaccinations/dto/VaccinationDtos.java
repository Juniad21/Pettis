// Shapes for vaccinations and reminders.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.dto;

import com.pettis.vaccinations.model.DueStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class VaccinationDtos {
    private VaccinationDtos() {}

    public record VaccinationRequest(
            @NotNull(message = "Please choose a pet") Long petId,
            @NotBlank(message = "Vaccine name is required")
                    @Size(max = 100, message = "Vaccine name must be at most 100 characters") String vaccineName,
            @NotNull(message = "Vaccination date is required") LocalDate vaccinatedOn,
            LocalDate nextDueOn,
            @Size(max = 600, message = "Certificate link is too long") String certificateUrl,
            @Size(max = 500, message = "Notes must be at most 500 characters") String notes,
            Boolean reminderEnabled,
            @Min(value = 1, message = "Remind at least 1 day before")
                    @Max(value = 30, message = "Remind at most 30 days before") Integer reminderDaysBefore) {}

    /** daysUntilDue is null when there is no due date and negative when overdue. */
    public record VaccinationResponse(
            Long id, Long petId, String petName, String petPhotoUrl, String vaccineName,
            LocalDate vaccinatedOn, LocalDate nextDueOn, Long daysUntilDue, DueStatus dueStatus,
            String certificateUrl, String notes, boolean reminderEnabled, int reminderDaysBefore,
            boolean reminderSent) {}

    /** Never includes the API key. */
    public record EmailStatusResponse(String provider, boolean configured, String senderEmail) {}

    /** message is human-friendly and never contains the API key; on failure it says why. */
    public record ReminderResult(boolean sent, String message) {}

    /** message summarises the run and, when some emails failed, includes the last failure reason. */
    public record RunRemindersResponse(int checked, int sent, String message) {}
}
