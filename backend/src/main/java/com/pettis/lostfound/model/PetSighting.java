// One message from a person who saw the pet.
// Feature: Lost and Found.
package com.pettis.lostfound.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A finder's message sent from the public QR page ("I found this pet"). No login needed to create one.
 * petId and reportId are plain columns (no foreign keys), like PetReport.petId, so deleting a pet or a report
 * never fails because of a sighting. The finder's IP is never stored: only a salted SHA-256 used for rate limiting.
 */
// Written by a finder without login, read by the owner in the Activity tab
@Entity
@Table(name = "pet_sightings", indexes = {
        @Index(name = "idx_pet_sightings_pet_created", columnList = "pet_id, created_at"),
        @Index(name = "idx_pet_sightings_report", columnList = "report_id")
})
@Getter
@Setter
@NoArgsConstructor
public class PetSighting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pet_id", nullable = false)
    private Long petId;

    /** The pet's OPEN missing report when the sighting was sent, otherwise null. */
    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "tag_code", nullable = false, length = 40)
    private String tagCode;

    @Column(length = 100)
    private String finderName;

    @Column(length = 30)
    private String finderPhone;

    @Column(length = 150)
    private String finderEmail;

    @Column(nullable = false, length = 500)
    private String message;

    private Double latitude;

    private Double longitude;

    @Column(length = 200)
    private String locationText;

    /** Hex SHA-256 of (server salt + client IP). Only for rate limiting; the raw IP is never stored. */
    @Column(length = 64)
    private String clientIpHash;

    @Column(nullable = false)
    private boolean seenByOwner = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
