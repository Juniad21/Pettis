// One offer to foster.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A volunteer's offer to foster, one per volunteer and request. */
@Entity
@Table(name = "foster_offers", uniqueConstraints = {
        @UniqueConstraint(name = "uq_foster_offers_request_volunteer",
                columnNames = {"foster_request_id", "volunteer_id"})
}, indexes = {
        @Index(name = "idx_foster_offers_volunteer_id", columnList = "volunteer_id")
})
@Getter
@Setter
@NoArgsConstructor
public class FosterOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "foster_request_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private FosterRequest fosterRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "volunteer_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User volunteer;

    @Column(length = 200)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FosterOfferStatus status = FosterOfferStatus.OFFERED;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
