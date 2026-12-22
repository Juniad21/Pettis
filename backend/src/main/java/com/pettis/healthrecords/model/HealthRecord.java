// One health entry of a pet.
// Feature: Health Records.
package com.pettis.healthrecords.model;

import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One entry in a pet's digital health record (Stage 3): medical history, allergy, treatment or vet visit. */
@Entity
@Table(name = "health_records", indexes = {
        @Index(name = "idx_health_records_pet_id", columnList = "pet_id"),
        @Index(name = "idx_health_records_record_date", columnList = "record_date")
})
@Getter
@Setter
@NoArgsConstructor
public class HealthRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE in the database, so deleting a pet removes its records without touching Pet.java. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecordType type;

    @Column(nullable = false, length = 120)
    private String title;

    /** When it happened (diagnosis, reaction, treatment start or visit). Never in the future. */
    @Column(nullable = false)
    private LocalDate recordDate;

    @Column(columnDefinition = "text")
    private String details;

    /** Required for ALLERGY (checked in HealthRecordService), optional otherwise. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Severity severity;

    @Column(length = 100)
    private String vetName;

    @Column(length = 120)
    private String clinicName;

    @Column(length = 500)
    private String diagnosis;

    @Column(length = 500)
    private String treatment;

    @Column(length = 300)
    private String medication;

    /** Not before recordDate. */
    private LocalDate followUpDate;

    /**
     * True once the owner marked the follow-up as done. Nullable so ddl-auto=update can add the column to
     * existing rows; null counts as false (see isFollowUpDoneFlag).
     */
    @Column
    private Boolean followUpDone = false;

    @Column(length = 600)
    private String attachmentUrl;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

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

    /** followUpDone with null (rows created before the column existed) treated as false. */
    public boolean isFollowUpDoneFlag() {
        return Boolean.TRUE.equals(followUpDone);
    }
}
