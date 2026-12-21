// Ride requests of an owner or a provider.
// Feature: Pet Transport.
package com.pettis.transport.repository;

import com.pettis.auth.model.User;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.transport.model.TransportRequest;
import com.pettis.transport.model.TransportStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Separate queries per filter instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null. */
public interface TransportRequestRepository extends JpaRepository<TransportRequest, Long> {

    String FETCH = "select t from TransportRequest t join fetch t.owner join fetch t.pet left join fetch t.acceptedBy";

    @Query(FETCH + " where t.id = :id")
    Optional<TransportRequest> findDetail(@Param("id") Long id);

    long countByOwnerAndStatusIn(User owner, Collection<TransportStatus> statuses);

    @Query(value = FETCH + " where t.owner = :user order by t.createdAt desc, t.id desc",
            countQuery = "select count(t) from TransportRequest t where t.owner = :user")
    Page<TransportRequest> findForOwner(@Param("user") User user, Pageable pageable);

    @Query(value = FETCH + " where t.owner = :user and t.status = :status order by t.createdAt desc, t.id desc",
            countQuery = "select count(t) from TransportRequest t where t.owner = :user and t.status = :status")
    Page<TransportRequest> findForOwnerAndStatus(@Param("user") User user, @Param("status") TransportStatus status,
                                                 Pageable pageable);

    @Query(value = "select t from TransportRequest t join fetch t.owner join fetch t.pet"
            + " where t.status = :status and t.pickupTime > :now order by t.createdAt desc, t.id desc",
            countQuery = "select count(t) from TransportRequest t where t.status = :status and t.pickupTime > :now")
    Page<TransportRequest> findBoard(@Param("status") TransportStatus status, @Param("now") Instant now,
                                     Pageable pageable);

    @Query(value = "select t from TransportRequest t join fetch t.owner join fetch t.pet"
            + " where t.status = :status and t.pickupTime > :now and lower(t.pickupAddress) like :city"
            + " order by t.createdAt desc, t.id desc",
            countQuery = "select count(t) from TransportRequest t where t.status = :status and t.pickupTime > :now"
                    + " and lower(t.pickupAddress) like :city")
    Page<TransportRequest> findBoardInCity(@Param("status") TransportStatus status, @Param("now") Instant now,
                                           @Param("city") String cityLike, Pageable pageable);

    @Query(value = FETCH + " where t.acceptedBy = :provider order by t.pickupTime desc, t.id desc",
            countQuery = "select count(t) from TransportRequest t where t.acceptedBy = :provider")
    Page<TransportRequest> findAcceptedBy(@Param("provider") ServiceProvider provider, Pageable pageable);

    /** Marks REQUESTED requests whose pickup time has passed as EXPIRED; bumps the version like an entity update. */
    @Modifying
    @Query("update TransportRequest t set t.status = :expired, t.updatedAt = :now, t.version = t.version + 1"
            + " where t.status = :requested and t.pickupTime < :now")
    int expireOverdue(@Param("requested") TransportStatus requested, @Param("expired") TransportStatus expired,
                      @Param("now") Instant now);
}
