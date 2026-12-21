// One demo place.
// Feature: Nearby Services.
package com.pettis.nearby.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A fictional demo entry for the Nearby Services Map (Module 2, Anik), used when Google Places is not configured
 * or fails. Names say "(demo data)"; there are no real businesses or phone numbers here.
 */
@Entity
@Table(name = "nearby_sample_places")
@Getter
@Setter
@NoArgsConstructor
public class NearbySamplePlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NearbyCategory category;

    @Column(nullable = false, length = 300)
    private String address;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(length = 40)
    private String phone;

    /** "Open 24 hours" or "Daily 09:00-21:00" (app timezone); null when unknown. */
    @Column(length = 100)
    private String openingHours;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
