// Bookings of an owner or a provider.
// Feature: Services and Bookings.
package com.pettis.bookings.repository;

import com.pettis.auth.model.User;
import com.pettis.bookings.model.Booking;
import com.pettis.bookings.model.BookingStatus;
import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.petid.model.Pet;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Separate queries per filter instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null. */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    String FETCH = "select b from Booking b join fetch b.owner join fetch b.pet join fetch b.offering"
            + " join fetch b.provider pr join fetch pr.user";

    @Query(FETCH + " where b.id = :id")
    Optional<Booking> findDetail(@Param("id") Long id);

    long countByOwnerAndStatusIn(User owner, Collection<BookingStatus> statuses);

    boolean existsByPetAndOfferingAndPreferredTimeAndStatusIn(Pet pet, ServiceOffering offering, Instant preferredTime,
                                                              Collection<BookingStatus> statuses);

    boolean existsByOffering(ServiceOffering offering);

    long countByProviderAndStatus(ServiceProvider provider, BookingStatus status);

    @Query(value = FETCH + " where b.owner = :user order by b.updatedAt desc, b.id desc",
            countQuery = "select count(b) from Booking b where b.owner = :user")
    Page<Booking> findForOwner(@Param("user") User user, Pageable pageable);

    @Query(value = FETCH + " where b.owner = :user and b.status = :status order by b.updatedAt desc, b.id desc",
            countQuery = "select count(b) from Booking b where b.owner = :user and b.status = :status")
    Page<Booking> findForOwnerAndStatus(@Param("user") User user, @Param("status") BookingStatus status,
                                        Pageable pageable);

    @Query(value = FETCH + " where b.provider = :provider order by b.updatedAt desc, b.id desc",
            countQuery = "select count(b) from Booking b where b.provider = :provider")
    Page<Booking> findForProvider(@Param("provider") ServiceProvider provider, Pageable pageable);

    @Query(value = FETCH + " where b.provider = :provider and b.status = :status"
            + " order by b.updatedAt desc, b.id desc",
            countQuery = "select count(b) from Booking b where b.provider = :provider and b.status = :status")
    Page<Booking> findForProviderAndStatus(@Param("provider") ServiceProvider provider,
                                           @Param("status") BookingStatus status, Pageable pageable);

    /** Confirmed bookings of the provider (other than :id) starting in (from, to); overlap is checked in Java. */
    @Query("select b from Booking b join fetch b.offering where b.provider = :provider and b.status = :status"
            + " and b.id <> :id and b.confirmedTime > :from and b.confirmedTime < :to")
    List<Booking> findConfirmedStartingBetween(@Param("provider") ServiceProvider provider,
                                               @Param("status") BookingStatus status, @Param("id") Long excludeId,
                                               @Param("from") Instant from, @Param("to") Instant to);
}
