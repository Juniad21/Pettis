// One check-in for a challenge.
// Feature: Games and Challenges.
package com.pettis.play.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * One day's check-in on a challenge (Module 3, Moune). points is non-zero only on the check-in that completed the
 * challenge for its period, which is how completed periods and weekly leaderboard points are counted.
 */
@Entity
@Table(name = "challenge_checkins",
        uniqueConstraints = @UniqueConstraint(name = "uq_challenge_checkins_user_challenge_day",
                columnNames = {"user_id", "challenge_id", "checkin_date"}),
        indexes = @Index(name = "idx_challenge_checkins_user_date", columnList = "user_id, checkin_date"))
@Getter
@Setter
@NoArgsConstructor
public class ChallengeCheckin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "challenge_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Challenge challenge;

    private Long petId;

    @Column(name = "checkin_date", nullable = false)
    private LocalDate checkinDate;

    @Column(length = 200)
    private String note;

    @Column(length = 600)
    private String photoUrl;

    @Column(nullable = false)
    private int points = 0;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
