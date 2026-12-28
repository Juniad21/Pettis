// One lost or found report.
// Feature: Lost and Found.
package com.pettis.lostfound.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A missing or found pet report (Module 2, Lost &amp; Found).
 * petId is a plain column with no foreign key, so deleting a pet never fails because of a report.
 * The reporter foreign key is ON DELETE CASCADE, so deleting a user removes their reports.
 */
@Entity
@Table(name = "pet_reports", indexes = {
        @Index(name = "idx_pet_reports_reporter", columnList = "reporter_id"),
        @Index(name = "idx_pet_reports_type_status", columnList = "type, status"),
        @Index(name = "idx_pet_reports_species", columnList = "species"),
        @Index(name = "idx_pet_reports_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class PetReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private PetReportType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private PetReportStatus status = PetReportStatus.OPEN;

    /** One of the reporter's own pets, if they picked one. No foreign key on purpose. */
    @Column(name = "pet_id")
    private Long petId;

    @Column(length = 60)
    private String petName;

    @Column(name = "species", nullable = false, length = 40)
    private String species;

    @Column(length = 60)
    private String breed;

    @Column(nullable = false, length = 60)
    private String color;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private PetReportSize sizeLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PetReportGender gender = PetReportGender.UNKNOWN;

    private Integer approxAgeYears;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(length = 300)
    private String distinguishingMarks;

    @Column(length = 600)
    private String photoUrl;

    /** Date last seen (MISSING) or found (FOUND). */
    @Column(nullable = false)
    private LocalDate eventDate;

    /** An area or street, never a private home address. */
    @Column(nullable = false, length = 200)
    private String locationText;

    private Double latitude;

    private Double longitude;

    // MODIFY: a new field is a new column, added by Hibernate at the next start. Keep it nullable for the old rows:
    //   private Integer reward;
    // Next: PetReportDtos -> PetReportService (apply, toResponse) -> PetReportForm.js -> ReportDetailPage.js.
    @Column(nullable = false, length = 100)
    private String contactName;

    @Column(nullable = false, length = 30)
    private String contactPhone;

    @Column(length = 150)
    private String contactEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    // ---- QR + Lost & Found link (all nullable, so existing rows keep working) ----

    /** When the owner last got a "no new sightings" reminder for this report. */
    @Column(name = "last_follow_up_at")
    private Instant lastFollowUpAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolved_reason", length = 20)
    private LostFoundResolvedReason resolvedReason;

    @Column(name = "resolved_note", length = 300)
    private String resolvedNote;

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
