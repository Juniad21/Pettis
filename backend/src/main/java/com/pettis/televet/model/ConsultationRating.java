// One rating of a consultation.
// Feature: Tele-Vet.
package com.pettis.televet.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** The owner's 1-5 star rating of a completed consultation. One per consultation. */
@Entity
@Table(name = "consultation_ratings", indexes = {
        @Index(name = "idx_consultation_ratings_vet_id", columnList = "vet_id"),
        @Index(name = "idx_consultation_ratings_owner_id", columnList = "owner_id")
})
@Getter
@Setter
@NoArgsConstructor
public class ConsultationRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consultation_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Consultation consultation;

    /** Denormalised from the consultation so a vet's reviews and average are one indexed query. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User vet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @Column(nullable = false)
    private int stars;

    @Column(length = 500)
    private String review;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
