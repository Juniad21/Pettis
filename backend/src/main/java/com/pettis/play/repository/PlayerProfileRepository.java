// Points and streaks of each player.
// Feature: Games and Challenges.
package com.pettis.play.repository;

import com.pettis.play.model.PlayerProfile;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerProfileRepository extends JpaRepository<PlayerProfile, Long> {

    Optional<PlayerProfile> findByUserId(Long userId);

    /** Serialises point awards for one user. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PlayerProfile p where p.user.id = :userId")
    Optional<PlayerProfile> lockByUserId(@Param("userId") Long userId);

    @Query("select p from PlayerProfile p join fetch p.user where p.showOnLeaderboard = true and p.totalPoints > 0 "
            + "order by p.totalPoints desc, p.level desc, p.user.id asc")
    List<PlayerProfile> topAllTime(Pageable pageable);

    @Query("select count(p) from PlayerProfile p where p.showOnLeaderboard = true and p.totalPoints > :points "
            + "and p.user.id <> :userId")
    long countVisibleAbove(@Param("points") int points, @Param("userId") Long userId);

    @Query("select p from PlayerProfile p join fetch p.user where p.user.id in :userIds")
    List<PlayerProfile> findWithUserByUserIds(@Param("userIds") Collection<Long> userIds);
}
