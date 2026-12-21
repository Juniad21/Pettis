// One booking.
// Feature: Services and Bookings.
package com.pettis.bookings.model;

import com.pettis.auth.model.User;
import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** An owner's booking request for one offering of a provider, for one of their pets (Module 3, Zarif). */
@Entity
@Table(name = "bookings", indexes = {
        @Index(name = "idx_bookings_owner_id", columnList = "owner_id"),
        @Index(name = "idx_bookings_provider_id", columnList = "provider_id"),
        @Index(name = "idx_bookings_offering_id", columnList = "offering_id"),
        @Index(name = "idx_bookings_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ServiceProvider provider;

    /** Kept when the offering is later deactivated (offerings with bookings are never deleted). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ServiceOffering offering;

    /** ON DELETE CASCADE in the database, so deleting a pet removes its bookings without touching Pet.java. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Column(nullable = false)
    private Instant preferredTime;

    @Column(length = 500)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private BookingStatus status = BookingStatus.REQUESTED;

    /** Set by the provider on confirm; may differ from preferredTime. */
    private Instant confirmedTime;

    @Column(length = 300)
    private String providerNote;

    /** Offering price when the booking was requested (null: "ask"). */
    @Column(precision = 10, scale = 2)
    private BigDecimal priceQuoted;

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
