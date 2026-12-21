// One badge earned by a player.
// Feature: Games and Challenges.
package com.pettis.play.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A badge a user has earned (Module 3, Moune). One row per user and badge. */
@Entity
@Table(name = "player_badges",
        uniqueConstraints = @UniqueConstraint(name = "uq_player_badges_user_badge", columnNames = {"user_id", "badge"}))
@Getter
@Setter
@NoArgsConstructor
public class PlayerBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BadgeType badge;

    @Column(name = "earned_at", nullable = false)
    private Instant earnedAt;
}
