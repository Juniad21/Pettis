// Shapes for reports and matches.
// Feature: Lost and Found.
package com.pettis.lostfound.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportSize;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Module 2: Lost &amp; Found Pets. */
public final class PetReportDtos {
    private PetReportDtos() {}

    // What PetReportForm.js sends. The annotations are the validation; the message is shown under the input.
    // MODIFY: add a new field at the end, for example:
    //   , @Min(value = 0, message = "Reward cannot be negative") Integer reward
    //   The unit tests also call new PetReportRequest(...) in 3 places: add a null there, or start without the tests
    //   (mvn spring-boot:run "-Dmaven.test.skip=true").
    public record PetReportRequest(
            @NotNull(message = "Choose Missing or Found") PetReportType type,
            Long petId,
            @Size(max = 60, message = "Pet name must be at most 60 characters") String petName,
            @NotBlank(message = "Species is required")
                    @Size(max = 40, message = "Species must be at most 40 characters") String species,
            @Size(max = 60, message = "Breed must be at most 60 characters") String breed,
            @NotBlank(message = "Color is required")
                    @Size(max = 60, message = "Color must be at most 60 characters") String color,
            PetReportSize sizeLabel,
            PetReportGender gender,
            @Min(value = 0, message = "Age cannot be negative")
                    @Max(value = 40, message = "Age looks too high") Integer approxAgeYears,
            @NotBlank(message = "Description is required")
                    @Size(max = 1000, message = "Description must be at most 1000 characters") String description,
            @Size(max = 300, message = "Distinguishing marks must be at most 300 characters") String distinguishingMarks,
            @Size(max = 600, message = "Photo link is too long")
                    @Pattern(regexp = "^(https?://\\S+)?$", message = "Photo must be an http(s) link") String photoUrl,
            @NotNull(message = "Date is required") LocalDate eventDate,
            @NotBlank(message = "Location is required")
                    @Size(max = 200, message = "Location must be at most 200 characters") String locationText,
            @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
                    @DecimalMax(value = "90", message = "Latitude must be between -90 and 90") Double latitude,
            @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
                    @DecimalMax(value = "180", message = "Longitude must be between -180 and 180") Double longitude,
            @NotBlank(message = "Contact name is required")
                    @Size(max = 100, message = "Contact name must be at most 100 characters") String contactName,
            @NotBlank(message = "Contact phone is required")
                    @Size(min = 5, max = 30, message = "Enter a valid phone number")
                    @Pattern(regexp = "^[0-9+()\\-\\s.]*$", message = "Phone may contain only digits, spaces, + - ( )")
                    String contactPhone,
            @Email(message = "Enter a valid email address")
                    @Size(max = 150, message = "Email must be at most 150 characters") String contactEmail) {}

    // MODIFY: a new field also needs its value in PetReportService.toResponse, in the same order. toSummary is for the list.
    /** Full report for the detail page. Contact fields are only served to logged-in users. */
    public record PetReportResponse(
            Long id, PetReportType type, PetReportStatus status, Long petId, String petName, String species,
            String breed, String color, PetReportSize sizeLabel, PetReportGender gender, Integer approxAgeYears,
            String description, String distinguishingMarks, String photoUrl, LocalDate eventDate,
            String locationText, Double latitude, Double longitude, String contactName, String contactPhone,
            String contactEmail, String reporterName, @JsonProperty("isMine") boolean mine,
            Instant createdAt, Instant updatedAt, Instant resolvedAt,
            // QR + Lost & Found link: why it was resolved, the owner's note, and days from last seen to resolved
            LostFoundResolvedReason resolvedReason, String resolvedNote, Long daysMissing) {}

    /**
     * List item. Never contains the full phone, the email or exact coordinates: only a masked phone and a flag.
     * distanceKm is set when the search was "near me" or when the item is a match with coordinates on both sides.
     */
    public record PetReportSummary(
            Long id, PetReportType type, PetReportStatus status, String petName, String species, String breed,
            String color, PetReportSize sizeLabel, PetReportGender gender, String photoUrl, LocalDate eventDate,
            String locationText, String descriptionPreview, Double distanceKm, String maskedPhone,
            boolean contactAvailable, @JsonProperty("isMine") boolean mine, Instant createdAt,
            Instant resolvedAt) {}

    public record PetReportPage(List<PetReportSummary> items, int page, int size, long totalElements,
                                int totalPages) {}

    /** score is 0..100; reasons are human readable ("Same color: brown", "4.2 km apart"). */
    public record MatchResult(PetReportSummary report, int score, List<String> reasons) {}

    public enum CompareFlag { MATCH, DIFFERENT, UNKNOWN }

    /** One row of the compare table: a value per report (null when unknown) and whether they agree. */
    public record CompareField(String field, String label, List<String> values, CompareFlag flag) {}

    public record CompareResponse(List<PetReportSummary> reports, List<CompareField> fields) {}

    /** reason and note are optional (QR link); without a reason a MISSING report gets a default one. */
    public record ResolveRequest(@NotNull(message = "resolved is required") Boolean resolved,
                                 LostFoundResolvedReason reason,
                                 @Size(max = 300, message = "Note must be at most 300 characters") String note) {}

    public enum SearchLevel { GOOD, CAUTION, POOR }

    /**
     * "Is now a good time to go out and search?" from Open-Meteo. available=false means no weather could be
     * fetched (message says why); every other field may then be null. Times are local to the location.
     */
    public record WeatherAdvice(
            boolean available, String message, SearchLevel level, List<String> reasons, List<String> tips,
            Double temperatureC, Double apparentTemperatureC, Double windKmh, Double precipitationMm,
            Integer rainProbability, Integer weatherCode, String conditions, String bestWindowStart,
            String bestWindowEnd, SearchLevel bestWindowLevel, String placeName, Double latitude,
            Double longitude, String attribution) {}
}
