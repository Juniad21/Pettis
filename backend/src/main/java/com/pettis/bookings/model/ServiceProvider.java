// One business.
// Feature: Services and Bookings.
package com.pettis.bookings.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Business profile of a PROVIDER account (Module 3, Zarif). One per user, created at registration. */
@Entity
@Table(name = "service_providers", indexes = {
        @Index(name = "idx_service_providers_type", columnList = "type"),
        @Index(name = "idx_service_providers_city", columnList = "city"),
        @Index(name = "idx_service_providers_active", columnList = "active")
})
@Getter
@Setter
@NoArgsConstructor
public class ServiceProvider {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE: deleting the user removes the provider profile. */
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private ProviderType type;

    @Column(nullable = false, length = 120)
    private String businessName;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 80)
    private String area;

    @Column(length = 250)
    private String address;

    private Double latitude;

    private Double longitude;

    @Column(length = 30)
    private String phone;

    @Column(length = 600)
    private String photoUrl;

    @Column(length = 120)
    private String openingHours;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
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
