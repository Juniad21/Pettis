// One volunteer's profile.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * The profile of a VOLUNTEER account (Module 3, Pronoy). The phone is private: it is only shown to the reporter,
 * SOS owner or pet owner of a case this volunteer has claimed, and to the poster of a foster request they matched.
 */
@Entity
@Table(name = "volunteer_profiles", indexes = {
        @Index(name = "idx_volunteer_profiles_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class VolunteerProfile {

    public static final int DEFAULT_RADIUS_KM = 15;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 80)
    private String area;

    private Double latitude;

    private Double longitude;

    @Column(nullable = false)
    private int radiusKm = DEFAULT_RADIUS_KM;

    @ElementCollection(fetch = FetchType.EAGER)
    // Hibernate 6.5 rejects @OnDelete on an element collection, so ON DELETE CASCADE is in the foreign key definition
    @CollectionTable(name = "volunteer_profile_skills", joinColumns = @JoinColumn(name = "profile_id"),
            foreignKey = @ForeignKey(name = "fk_volunteer_profile_skills_profile", foreignKeyDefinition =
                    "foreign key (profile_id) references volunteer_profiles (id) on delete cascade"))
    @Enumerated(EnumType.STRING)
    @Column(name = "skill", nullable = false, length = 30)
    private Set<VolunteerSkill> skills = EnumSet.noneOf(VolunteerSkill.class);

    @Column(nullable = false)
    private boolean hasVehicle;

    @Column(nullable = false)
    private boolean canFoster;

    @Column(nullable = false)
    private int fosterCapacity;

    @Column(length = 500)
    private String bio;

    /** Private. */
    @Column(length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private VolunteerStatus status = VolunteerStatus.AVAILABLE;

    @Column(nullable = false)
    private int rescuesCompleted;

    @Column(nullable = false)
    private int fostersCompleted;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
