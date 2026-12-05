package com.pettis.repository;

import com.pettis.model.PetSighting;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Finder messages from the public QR page. Every query is scoped to one pet or one report. */
public interface PetSightingRepository extends JpaRepository<PetSighting, Long> {

    /** Sightings of one pet at or after a time, newest first (at most 200, for the activity timeline). */
    List<PetSighting> findTop200ByPetIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(Long petId, Instant from);

    /** Sightings linked to a report (used when the report has no pet picked). */
    List<PetSighting> findTop200ByReportIdOrderByCreatedAtDesc(Long reportId);

    Optional<PetSighting> findFirstByPetIdOrderByCreatedAtDesc(Long petId);

    boolean existsByPetIdAndCreatedAtGreaterThanEqual(Long petId, Instant from);
}
