// Check-ins of a challenge.
// Feature: Games and Challenges.
package com.pettis.play.repository;

import com.pettis.play.model.ChallengeCheckin;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChallengeCheckinRepository extends JpaRepository<ChallengeCheckin, Long> {

    boolean existsByUserIdAndChallengeIdAndCheckinDate(Long userId, Long challengeId, LocalDate checkinDate);

    long countByUserIdAndChallengeIdAndCheckinDateBetween(Long userId, Long challengeId, LocalDate from, LocalDate to);

    @Query("select c from ChallengeCheckin c join fetch c.challenge where c.user.id = :userId "
            + "and c.checkinDate between :from and :to")
    List<ChallengeCheckin> findForUserBetween(@Param("userId") Long userId, @Param("from") LocalDate from,
                                              @Param("to") LocalDate to);

    /** Completed challenge periods: the check-ins that carried the challenge points. */
    long countByUserIdAndPointsGreaterThan(Long userId, int points);

    /** [userId, sum of points] for check-ins on or after the day. */
    @Query("select c.user.id, sum(c.points) from ChallengeCheckin c where c.checkinDate >= :since and c.points > 0 "
            + "group by c.user.id")
    List<Object[]> sumPointsSince(@Param("since") LocalDate since);
}
