// One pet that can give blood.
// Feature: Blood Donors.
package com.pettis.blooddonors.model;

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

/**
 * A dog or cat registered as a blood donor by its owner (Module 3, Pronoy). One profile per pet. The health answers
 * are self-declared; final screening and cross-matching are always done by a veterinarian.
 */
@Entity
@Table(name = "blood_donor_profiles", indexes = {
        @Index(name = "idx_blood_donor_profiles_owner_id", columnList = "owner_id"),
        @Index(name = "idx_blood_donor_profiles_species_type", columnList = "species, blood_type")
})
@Getter
@Setter
@NoArgsConstructor
public class BloodDonorProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5)
    private BloodSpecies species;

    @Column(name = "blood_type", nullable = false, length = 20)
    private String bloodType;

    @Column(nullable = false)
    private Double weightKg;

    @Column(nullable = false)
    private Integer ageYears;

    @Column(nullable = false)
    private boolean vaccinationUpToDate;

    @Column(nullable = false)
    private boolean healthyNoMedication;

    private LocalDate lastDonationDate;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 80)
    private String area;

    private Double latitude;

    private Double longitude;

    /** The owner's switch. Availability on read also respects the donation cooldown (see BloodRules). */
    @Column(nullable = false)
    private boolean available = true;

    @Column(length = 300)
    private String notes;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
