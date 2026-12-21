// Foster requests.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.auth.model.User;
import com.pettis.rescue.model.FosterRequest;
import com.pettis.rescue.model.FosterStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Board filters are LIKE patterns (never null), because PostgreSQL cannot type a null parameter. */
public interface FosterRequestRepository extends JpaRepository<FosterRequest, Long> {

    String FETCH = "select f from FosterRequest f join fetch f.poster left join fetch f.matchedVolunteer";

    @Query(FETCH + " where f.id = :id")
    Optional<FosterRequest> findDetail(@Param("id") Long id);

    @Query(value = FETCH + " where f.status = :status and lower(f.species) like :species and lower(f.city) like :city"
            + " order by f.createdAt desc, f.id desc",
            countQuery = "select count(f) from FosterRequest f where f.status = :status"
                    + " and lower(f.species) like :species and lower(f.city) like :city")
    Page<FosterRequest> findBoard(@Param("status") FosterStatus status, @Param("species") String speciesLike,
                                  @Param("city") String cityLike, Pageable pageable);

    @Query(value = FETCH + " where f.poster = :poster order by f.createdAt desc, f.id desc",
            countQuery = "select count(f) from FosterRequest f where f.poster = :poster")
    Page<FosterRequest> findForPoster(@Param("poster") User poster, Pageable pageable);

    long countByPosterAndStatus(User poster, FosterStatus status);
}
