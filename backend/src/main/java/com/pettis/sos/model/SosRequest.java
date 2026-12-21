// One emergency request.
// Feature: Emergency SOS.
package com.pettis.sos.model;

import com.pettis.auth.model.User;
import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * An emergency SOS request (Module 2, Moinuddin). The pet's name, species, breed and age are copied at submit time
 * so the request stays readable even if the pet is edited later.
 */
@Entity
@Table(name = "sos_requests", indexes = {
        @Index(name = "idx_sos_requests_owner_id", columnList = "owner_id"),
        @Index(name = "idx_sos_requests_pet_id", columnList = "pet_id"),
        @Index(name = "idx_sos_requests_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class SosRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE in the database, like the other feature tables. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    /** Deleting a pet deletes its SOS requests in the database, without touching Pet.java. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    // ---------- pet snapshot (copied at submit time) ----------

    @Column(nullable = false, length = 60)
    private String petName;

    @Column(nullable = false, length = 40)
    private String species;

    @Column(length = 60)
    private String breed;

    private Integer ageYears;

    // ---------- the emergency ----------

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SosAssistanceType assistanceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SosUrgency urgency;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, length = 300)
    private String incidentAddress;

    private Double latitude;

    private Double longitude;

    @Column(length = 150)
    private String landmark;

    @Column(nullable = false, length = 30)
    private String contactPhone;

    @Column(nullable = false, length = 100)
    private String contactName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SosStatus status = SosStatus.OPEN;

    @Column(length = 500)
    private String responderNote;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** Set when the request is marked RESOLVED. */
    private Instant resolvedAt;

    // ---------- community SOS board (all nullable so existing rows keep working) ----------

    /** The helper whose offer the owner accepted. Deleting that user keeps the request (SET NULL). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responding_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User respondingUser;

    private Instant acceptedAt;

    /** Optional note from the owner once the request is RESOLVED. */
    @Column(length = 300)
    private String thankYouNote;

    /**
     * Approximate area shown on the board and used by its text search (never the exact address), derived with
     * SosPrivacy.approximateArea on every save. Null on rows created before the board existed.
     */
    @Column(length = 120)
    private String approxArea;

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
