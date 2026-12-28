// A vet's public profile.
// Feature: Tele-Vet.
package com.pettis.televet.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Professional profile of a VET account (Module 3, Tele-Vet). One per user, created at registration. */
@Entity
@Table(name = "vet_profiles", indexes = {
        @Index(name = "idx_vet_profiles_available", columnList = "available"),
        @Index(name = "idx_vet_profiles_average_rating", columnList = "average_rating")
})
@Getter
@Setter
@NoArgsConstructor
public class VetProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE: deleting the user removes the profile. */
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = 60)
    private String licenseNumber;

    @Column(nullable = false, length = 120)
    private String clinicName;

    @Column(length = 80)
    private String specialization;

    private Integer experienceYears;

    @Column(length = 1000)
    private String bio;

    /** Display only: Pettis takes no payments. */
    @Column(precision = 10, scale = 2)
    private BigDecimal consultationFee;

    @Column(length = 120)
    private String languages;

    // MODIFY: a new field is a new column, added by Hibernate at the next start. Keep it nullable for the old rows:
    //   @Column(length = 200)
    //   private String clinicAddress;
    // Next: VetDtos -> VetProfileService (update, toOwnView, publicProfile) -> VetProfilePage.js -> VetDetailPage.js.
    @Column(nullable = false)
    private boolean available = true;

    /** Shown as a Verified / Unverified badge. No admin UI sets it yet. */
    @Column(nullable = false)
    private boolean verified = false;

    @Column(name = "average_rating", nullable = false)
    private double averageRating = 0;

    @Column(nullable = false)
    private int ratingCount = 0;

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
