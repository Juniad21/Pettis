// SOS requests of an owner and of the board.
// Feature: Emergency SOS.
package com.pettis.sos.repository;

import com.pettis.auth.model.User;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Owner reads are scoped to the owner; every read fetches what the response needs (open-in-view is off).
 * Board filters are passed as collections and a LIKE pattern (never null) because PostgreSQL cannot type a null
 * parameter in "(:x is null or ...)".
 */
public interface SosRequestRepository extends JpaRepository<SosRequest, Long> {

    /** All of the owner's requests, newest first. */
    @Query("select s from SosRequest s join fetch s.pet left join fetch s.respondingUser where s.owner = :owner"
            + " order by s.createdAt desc, s.id desc")
    List<SosRequest> findByOwnerOrderByCreatedAtDesc(@Param("owner") User owner);

    /** The owner's requests with one status, newest first. */
    @Query("select s from SosRequest s join fetch s.pet left join fetch s.respondingUser where s.owner = :owner"
            + " and s.status = :status order by s.createdAt desc, s.id desc")
    List<SosRequest> findForOwnerAndStatus(@Param("owner") User owner, @Param("status") SosStatus status);

    /** Empty when the request does not exist or belongs to someone else (the service turns both into a 404). */
    @Query("select s from SosRequest s join fetch s.pet left join fetch s.respondingUser"
            + " where s.id = :id and s.owner = :owner")
    Optional<SosRequest> findByIdAndOwner(@Param("id") Long id, @Param("owner") User owner);

    /** Used for the active-request limit (OPEN or ACKNOWLEDGED). */
    long countByOwnerAndStatusIn(User owner, Collection<SosStatus> statuses);

    /**
     * The community board: other users' requests in the given statuses, types and urgencies, OPEN ones only when
     * created at or after openSince (48 hours), with the approximate area matching the LIKE pattern ("%" for all).
     * Most urgent first, then newest.
     */
    @Query(value = "select s from SosRequest s join fetch s.pet join fetch s.owner"
            + " where s.owner <> :viewer and s.status in :statuses and s.assistanceType in :types"
            + " and s.urgency in :urgencies"
            + " and (s.status <> com.pettis.sos.model.SosStatus.OPEN or s.createdAt >= :openSince)"
            + " and lower(coalesce(s.approxArea, '')) like :area escape '\\'"
            + " order by case s.urgency when com.pettis.sos.model.SosUrgency.CRITICAL then 0"
            + " when com.pettis.sos.model.SosUrgency.HIGH then 1 else 2 end, s.createdAt desc, s.id desc",
            countQuery = "select count(s) from SosRequest s"
                    + " where s.owner <> :viewer and s.status in :statuses and s.assistanceType in :types"
                    + " and s.urgency in :urgencies"
                    + " and (s.status <> com.pettis.sos.model.SosStatus.OPEN or s.createdAt >= :openSince)"
                    + " and lower(coalesce(s.approxArea, '')) like :area escape '\\'")
    Page<SosRequest> findBoard(@Param("viewer") User viewer, @Param("statuses") Collection<SosStatus> statuses,
                               @Param("types") Collection<SosAssistanceType> types,
                               @Param("urgencies") Collection<SosUrgency> urgencies,
                               @Param("openSince") Instant openSince, @Param("area") String area,
                               Pageable pageable);

    /**
     * One request with everything the board detail needs. Not owner-scoped on purpose: SosBoardService decides
     * what the viewer may see (and answers 404 when it is nothing).
     */
    @Query("select s from SosRequest s join fetch s.pet join fetch s.owner left join fetch s.respondingUser"
            + " where s.id = :id")
    Optional<SosRequest> findBoardItem(@Param("id") Long id);
}
