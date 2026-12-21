// One ride request.
// Feature: Pet Transport.
package com.pettis.transport.model;

import com.pettis.auth.model.User;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * An owner's request to move one of their pets (Module 3, Zarif). TRANSPORT providers see open requests on the
 * board; the first one to accept wins (optimistic lock on {@link #version}). The owner's contactPhone is only shown
 * to the provider who accepted.
 */
@Entity
@Table(name = "transport_requests", indexes = {
        @Index(name = "idx_transport_requests_owner_id", columnList = "owner_id"),
        @Index(name = "idx_transport_requests_accepted_by", columnList = "accepted_by_id"),
        @Index(name = "idx_transport_requests_status", columnList = "status"),
        @Index(name = "idx_transport_requests_pickup_time", columnList = "pickup_time")
})
@Getter
@Setter
@NoArgsConstructor
public class TransportRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Column(nullable = false, length = 250)
    private String pickupAddress;

    private Double pickupLat;

    private Double pickupLng;

    @Column(nullable = false, length = 250)
    private String destinationAddress;

    private Double destinationLat;

    private Double destinationLng;

    @Column(name = "pickup_time", nullable = false)
    private Instant pickupTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private VehiclePreference vehiclePreference = VehiclePreference.ANY;

    @Column(nullable = false)
    private boolean needsCarrier;

    @Column(nullable = false)
    private boolean ownerRidesAlong;

    private Double petWeightKg;

    @Column(length = 400)
    private String specialNeeds;

    @Column(precision = 10, scale = 2)
    private BigDecimal budgetAmount;

    @Column(nullable = false, length = 20)
    private String contactPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TransportStatus status = TransportStatus.REQUESTED;

    /** The TRANSPORT provider who accepted; null while REQUESTED. Set to null if the provider is deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "accepted_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private ServiceProvider acceptedBy;

    @Column(precision = 10, scale = 2)
    private BigDecimal quotedPrice;

    @Column(length = 300)
    private String providerNote;

    @Version
    private Long version;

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
