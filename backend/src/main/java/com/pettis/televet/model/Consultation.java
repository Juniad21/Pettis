// One consultation between an owner and a vet.
// Feature: Tele-Vet.
package com.pettis.televet.model;

import com.pettis.auth.model.User;
import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A tele-vet consultation an owner requests from a vet about one of their pets (Module 3). */
@Entity
@Table(name = "consultations", indexes = {
        @Index(name = "idx_consultations_owner_id", columnList = "owner_id"),
        @Index(name = "idx_consultations_vet_id", columnList = "vet_id"),
        @Index(name = "idx_consultations_pet_id", columnList = "pet_id"),
        @Index(name = "idx_consultations_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class Consultation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User vet;

    /** ON DELETE CASCADE in the database, so deleting a pet removes its consultations without touching Pet.java. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Column(nullable = false, length = 1000)
    private String concern;

    private Instant preferredTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ConsultationStatus status = ConsultationStatus.REQUESTED;

    /** Reason given when the vet declines. */
    @Column(length = 300)
    private String vetNote;

    /** Final written advice and prescription notes, set on completion. */
    @Column(length = 4000)
    private String advice;

    private LocalDate followUpDate;

    /** Optional https video-call link the vet pastes (Google Meet, Zoom...). */
    @Column(length = 500)
    private String meetingLink;

    // MODIFY: a new field is a new column, added by Hibernate at the next start. Keep it nullable for the old rows:
    //   private Boolean urgent;
    // Next: ConsultationDtos -> ConsultationService (create, toView) -> VetDetailPage.js -> ConsultationDetailPage.js.
    /** Last chat message id each side has seen, for the unread count. */
    private Long ownerLastReadId;

    private Long vetLastReadId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant completedAt;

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
