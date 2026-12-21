// One rescue case.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.model;

import com.pettis.auth.model.User;
import com.pettis.sos.model.SosUrgency;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A rescue case volunteers can claim (Module 3, Pronoy): from an SOS request (read-only link by sosRequestId, no
 * foreign key), a volunteer's QR tag scan (petId set) or a stray report. The first volunteer to claim wins
 * (optimistic lock on {@link #version}).
 */
@Entity
@Table(name = "rescue_cases", indexes = {
        @Index(name = "idx_rescue_cases_status", columnList = "status"),
        @Index(name = "idx_rescue_cases_reporter_id", columnList = "reporter_id"),
        @Index(name = "idx_rescue_cases_claimed_by_id", columnList = "claimed_by_id"),
        @Index(name = "idx_rescue_cases_sos_request_id", columnList = "sos_request_id"),
        @Index(name = "idx_rescue_cases_pet_id", columnList = "pet_id")
})
@Getter
@Setter
@NoArgsConstructor
public class RescueCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private RescueSource source;

    @Column(name = "sos_request_id")
    private Long sosRequestId;

    @Column(name = "pet_id")
    private Long petId;

    @Column(nullable = false, length = 40)
    private String species;

    @Column(nullable = false, length = 800)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_level", nullable = false, length = 10)
    private SosUrgency condition;

    @Column(length = 600)
    private String photoUrl;

    @Column(nullable = false, length = 250)
    private String address;

    private Double latitude;

    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private RescueStatus status = RescueStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claimed_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User claimedBy;

    private Instant claimedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 25)
    private RescueResolution resolution;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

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
