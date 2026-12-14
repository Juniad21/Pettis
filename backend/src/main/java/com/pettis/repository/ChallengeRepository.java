package com.pettis.repository;

import com.pettis.model.Challenge;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChallengeRepository extends JpaRepository<Challenge, Long> {

    List<Challenge> findByActiveTrueOrderByKindAscIdAsc();

    Optional<Challenge> findByIdAndActiveTrue(Long id);
}
