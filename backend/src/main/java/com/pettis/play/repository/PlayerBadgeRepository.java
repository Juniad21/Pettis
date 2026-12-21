// Badges a player has earned.
// Feature: Games and Challenges.
package com.pettis.play.repository;

import com.pettis.play.model.PlayerBadge;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerBadgeRepository extends JpaRepository<PlayerBadge, Long> {

    List<PlayerBadge> findByUserIdOrderByEarnedAtAsc(Long userId);

    /** Unique-constraint safe insert: returns 1 when the badge is new, 0 when the user already has it. */
    @Modifying
    @Query(value = "insert into player_badges (user_id, badge, earned_at) values (:userId, :badge, :earnedAt) "
            + "on conflict (user_id, badge) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("badge") String badge,
                       @Param("earnedAt") Instant earnedAt);
}
