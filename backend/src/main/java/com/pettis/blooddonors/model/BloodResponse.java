// One donor's answer or invitation.
// Feature: Blood Donors.
package com.pettis.blooddonors.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A donor's offer on a blood request, one per donor and request. invited=true marks an invitation the requester
 * sent to a donor found in the search; confirmedByDonor turns true once the donor answers it (or always, for
 * offers the donor made). Only confirmed offers can be accepted.
 */
@Entity
@Table(name = "blood_responses", uniqueConstraints = {
        @UniqueConstraint(name = "uq_blood_responses_request_donor", columnNames = {"request_id", "donor_profile_id"})
}, indexes = {
        @Index(name = "idx_blood_responses_donor_profile_id", columnList = "donor_profile_id")
})
@Getter
@Setter
@NoArgsConstructor
public class BloodResponse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private BloodRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donor_profile_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private BloodDonorProfile donorProfile;

    @Column(length = 200)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BloodResponseStatus status = BloodResponseStatus.OFFERED;

    @Column(nullable = false)
    private boolean invited;

    @Column(nullable = false)
    private boolean confirmedByDonor = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
