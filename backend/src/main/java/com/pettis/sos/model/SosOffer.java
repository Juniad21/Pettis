// One offer to help.
// Feature: Emergency SOS.
package com.pettis.sos.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Another user's offer to help with an SOS request (community SOS board). */
@Entity
@Table(name = "sos_offers", indexes = {
        @Index(name = "idx_sos_offers_sos_request_id", columnList = "sos_request_id"),
        @Index(name = "idx_sos_offers_helper_id", columnList = "helper_id")
})
@Getter
@Setter
@NoArgsConstructor
public class SosOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE: deleting the request (or its pet or owner) deletes its offers. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sos_request_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private SosRequest sosRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "helper_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User helper;

    @Column(length = 300)
    private String message;

    private Integer etaMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SosOfferStatus status = SosOfferStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
