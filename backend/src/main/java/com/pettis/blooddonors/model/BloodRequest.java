// One request for blood.
// Feature: Blood Donors.
package com.pettis.blooddonors.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A request for pet blood (Module 3, Pronoy). contactPhone is only shown to donors whose response the requester
 * accepted. patientPetId is a plain id of one of the requester's pets (no foreign key).
 */
@Entity
@Table(name = "blood_requests", indexes = {
        @Index(name = "idx_blood_requests_requester_id", columnList = "requester_id"),
        @Index(name = "idx_blood_requests_status", columnList = "status"),
        @Index(name = "idx_blood_requests_needed_by", columnList = "needed_by")
})
@Getter
@Setter
@NoArgsConstructor
public class BloodRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User requester;

    private Long patientPetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5)
    private BloodSpecies species;

    @Column(nullable = false, length = 20)
    private String bloodTypeNeeded;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BloodUrgency urgency;

    @Column(nullable = false, length = 120)
    private String clinicName;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 80)
    private String area;

    private Double latitude;

    private Double longitude;

    @Column(name = "needed_by", nullable = false)
    private Instant neededBy;

    @Column(nullable = false)
    private int unitsNeeded = 1;

    @Column(nullable = false, length = 20)
    private String contactPhone;

    @Column(length = 400)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BloodRequestStatus status = BloodRequestStatus.OPEN;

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
}
