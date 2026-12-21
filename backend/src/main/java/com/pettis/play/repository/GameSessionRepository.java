// Games played and weekly points.
// Feature: Games and Challenges.
package com.pettis.play.repository;

import com.pettis.play.model.GameSession;
import com.pettis.play.model.GameSessionStatus;
import com.pettis.play.model.GameType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameSessionRepository extends JpaRepository<GameSession, Long> {

    /** The caller's own session, locked so it can be submitted only once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from GameSession s where s.id = :id and s.user.id = :userId")
    Optional<GameSession> lockOwned(@Param("id") Long id, @Param("userId") Long userId);

    Page<GameSession> findByUserIdAndStatusOrderByCompletedAtDescIdDesc(Long userId, GameSessionStatus status,
                                                                         Pageable pageable);

    Page<GameSession> findByUserIdAndStatusAndGameTypeOrderByCompletedAtDescIdDesc(
            Long userId, GameSessionStatus status, GameType gameType, Pageable pageable);

    long countByUserIdAndStatus(Long userId, GameSessionStatus status);

    boolean existsByUserIdAndStatusAndGameTypeAndScoreGreaterThanEqual(Long userId, GameSessionStatus status,
                                                                         GameType gameType, Integer score);

    /** [userId, sum of pointsAwarded] for sessions completed since the instant. */
    @Query("select s.user.id, sum(s.pointsAwarded) from GameSession s where s.status = com.pettis.play.model.GameSessionStatus.COMPLETED "
            + "and s.completedAt >= :since group by s.user.id")
    List<Object[]> sumPointsSince(@Param("since") Instant since);
}
