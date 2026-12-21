// One real place from OpenStreetMap.
// Feature: Nearby Services.
package com.pettis.nearby.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A real pet-service place imported from OpenStreetMap (Overpass API) for Greater Dhaka by NearbyRealPlaceImporter.
 * Used by the Nearby Services Map when Google Places and live Overpass both fail. osmId is "osm-{type}-{id}", the
 * same id the live OpenStreetMap search returns, so saved places keep working with either source.
 * Nothing here is invented: every row comes from OpenStreetMap.
 */
@Entity
@Table(name = "nearby_real_places",
        uniqueConstraints = @UniqueConstraint(name = "uq_nearby_real_places_osm_id", columnNames = "osm_id"),
        indexes = @Index(name = "idx_nearby_real_places_lat_lng", columnList = "latitude, longitude"))
@Getter
@Setter
@NoArgsConstructor
public class NearbyRealPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "osm_id", nullable = false, length = 60)
    private String osmId;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NearbyCategory category;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(length = 300)
    private String address;

    @Column(length = 40)
    private String phone;

    @Column(length = 600)
    private String website;

    @Column(name = "opening_hours", length = 200)
    private String openingHours;

    @Column(nullable = false, length = 20)
    private String source = "OPENSTREETMAP";

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;
}
