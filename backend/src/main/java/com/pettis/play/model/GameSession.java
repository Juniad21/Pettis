// One game played, with its score.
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

/**
 * One game played (Module 3, Moune). payload holds what the server needs to grade it: the question ids for trivia,
 * the pair count and seed for memory. Scoring happens only on the server.
 */
@Entity
@Table(name = "game_sessions",
        indexes = @Index(name = "idx_game_sessions_user_type_completed", columnList = "user_id, game_type, completed_at"))
@Getter
@Setter
@NoArgsConstructor
public class GameSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "game_type", nullable = false, length = 20)
    private GameType gameType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private GameSessionStatus status = GameSessionStatus.STARTED;

    @Column(nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    private Integer score;

    @Column(nullable = false)
    private int pointsAwarded = 0;

    @Column(length = 80)
    private String details;
}
