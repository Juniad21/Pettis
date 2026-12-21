// Who looked at a pet's details.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.auth.model.User;
import com.pettis.rescue.model.RescueAccessLog;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RescueAccessLogRepository extends JpaRepository<RescueAccessLog, Long> {

    @Query("select l from RescueAccessLog l join fetch l.volunteer where l.id = :id and l.volunteer = :volunteer")
    Optional<RescueAccessLog> findByIdAndVolunteer(@Param("id") Long id, @Param("volunteer") User volunteer);

    /** Scan history of the given pets (the caller's own), newest first. The id list is never empty. */
    @Query(value = "select l from RescueAccessLog l join fetch l.volunteer where l.petId in :petIds"
            + " order by l.createdAt desc, l.id desc",
            countQuery = "select count(l) from RescueAccessLog l where l.petId in :petIds")
    Page<RescueAccessLog> findForPets(@Param("petIds") Collection<Long> petIds, Pageable pageable);

    long countByVolunteer(User volunteer);
}
