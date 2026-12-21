// Blood requests of an owner and of the board.
// Feature: Blood Donors.
package com.pettis.blooddonors.repository;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.model.BloodRequest;
import com.pettis.blooddonors.model.BloodRequestStatus;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.model.BloodUrgency;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Board filters are collections and a LIKE pattern (never null), because PostgreSQL cannot type a null parameter. */
public interface BloodRequestRepository extends JpaRepository<BloodRequest, Long> {

    String FETCH = "select r from BloodRequest r join fetch r.requester";

    @Query(FETCH + " where r.id = :id")
    Optional<BloodRequest> findDetail(@Param("id") Long id);

    @Query(FETCH + " where r.id = :id and r.requester = :requester")
    Optional<BloodRequest> findByIdAndRequester(@Param("id") Long id, @Param("requester") User requester);

    @Query(value = FETCH + " where r.requester = :requester order by r.createdAt desc, r.id desc",
            countQuery = "select count(r) from BloodRequest r where r.requester = :requester")
    Page<BloodRequest> findMine(@Param("requester") User requester, Pageable pageable);

    long countByRequesterAndStatus(User requester, BloodRequestStatus status);

    /** OPEN requests not yet past neededBy, most urgent first, then the soonest needed. */
    @Query(value = FETCH + " where r.status = com.pettis.blooddonors.model.BloodRequestStatus.OPEN and r.neededBy > :now"
            + " and r.species in :species and r.urgency in :urgencies and lower(r.city) like :city"
            + " order by case r.urgency when com.pettis.blooddonors.model.BloodUrgency.CRITICAL then 0"
            + " when com.pettis.blooddonors.model.BloodUrgency.URGENT then 1 else 2 end, r.neededBy asc, r.id asc",
            countQuery = "select count(r) from BloodRequest r where r.status = com.pettis.blooddonors.model.BloodRequestStatus.OPEN"
                    + " and r.neededBy > :now and r.species in :species and r.urgency in :urgencies"
                    + " and lower(r.city) like :city")
    Page<BloodRequest> findBoard(@Param("now") Instant now, @Param("species") Collection<BloodSpecies> species,
                                 @Param("urgencies") Collection<BloodUrgency> urgencies,
                                 @Param("city") String cityLike, Pageable pageable);

    @Modifying
    @Query("update BloodRequest r set r.status = :expired, r.updatedAt = :now"
            + " where r.status = :open and r.neededBy < :now")
    int expireOverdue(@Param("open") BloodRequestStatus open, @Param("expired") BloodRequestStatus expired,
                      @Param("now") Instant now);
}
