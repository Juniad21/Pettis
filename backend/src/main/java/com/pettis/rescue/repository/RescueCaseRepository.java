// The rescue case board.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.auth.model.User;
import com.pettis.rescue.model.RescueCase;
import com.pettis.rescue.model.RescueSource;
import com.pettis.rescue.model.RescueStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Filters are collections and a LIKE pattern (never null), because PostgreSQL cannot type a null parameter. */
public interface RescueCaseRepository extends JpaRepository<RescueCase, Long> {

    String FETCH = "select c from RescueCase c join fetch c.reporter left join fetch c.claimedBy";

    @Query(FETCH + " where c.id = :id")
    Optional<RescueCase> findDetail(@Param("id") Long id);

    @Query(value = FETCH + " where c.status in :statuses and c.source in :sources and lower(c.address) like :city"
            + " order by c.createdAt desc, c.id desc",
            countQuery = "select count(c) from RescueCase c where c.status in :statuses and c.source in :sources"
                    + " and lower(c.address) like :city")
    Page<RescueCase> findBoard(@Param("statuses") Collection<RescueStatus> statuses,
                               @Param("sources") Collection<RescueSource> sources,
                               @Param("city") String cityLike, Pageable pageable);

    @Query(value = FETCH + " where c.claimedBy = :user and c.status in :statuses"
            + " order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from RescueCase c where c.claimedBy = :user and c.status in :statuses")
    Page<RescueCase> findClaimedBy(@Param("user") User user, @Param("statuses") Collection<RescueStatus> statuses,
                                   Pageable pageable);

    long countByClaimedByAndStatusIn(User claimedBy, Collection<RescueStatus> statuses);

    long countByStatus(RescueStatus status);

    @Query(FETCH + " where c.sosRequestId in :sosIds and c.status in :statuses order by c.createdAt desc")
    List<RescueCase> findForSos(@Param("sosIds") Collection<Long> sosIds,
                                @Param("statuses") Collection<RescueStatus> statuses);

    @Query(FETCH + " where c.source = com.pettis.rescue.model.RescueSource.QR_SCAN and c.petId = :petId"
            + " and c.claimedBy = :volunteer and c.status in :statuses order by c.createdAt desc")
    List<RescueCase> findActiveQrCases(@Param("petId") Long petId, @Param("volunteer") User volunteer,
                                       @Param("statuses") Collection<RescueStatus> statuses);

    /** Cases the user reported, or that concern their SOS requests or their pets. Id lists are never empty. */
    @Query(value = FETCH + " where c.reporter = :user or c.sosRequestId in :sosIds or c.petId in :petIds"
            + " order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from RescueCase c where c.reporter = :user or c.sosRequestId in :sosIds"
                    + " or c.petId in :petIds")
    Page<RescueCase> findForStakeholder(@Param("user") User user, @Param("sosIds") Collection<Long> sosIds,
                                        @Param("petIds") Collection<Long> petIds, Pageable pageable);
}
