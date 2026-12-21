// Points, level and streak of a player.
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

/** Points, level and streak of one user in Play & Challenges (Module 3, Moune). Created on first use. */
@Entity
@Table(name = "player_profiles")
@Getter
@Setter
@NoArgsConstructor
public class PlayerProfile {

    public static final int POINTS_PER_LEVEL = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false)
    private int totalPoints = 0;

    /** 1 + totalPoints / 200, stored for quick reads. */
    @Column(nullable = false)
    private int level = 1;

    @Column(nullable = false)
    private int currentStreak = 0;

    @Column(nullable = false)
    private int longestStreak = 0;

    /** Last day (Asia/Dhaka) with a scored activity. */
    private LocalDate lastActiveDate;

    @Column(nullable = false)
    private boolean showOnLeaderboard = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public static int levelFor(int totalPoints) {
        return 1 + Math.max(0, totalPoints) / POINTS_PER_LEVEL;
    }
}
