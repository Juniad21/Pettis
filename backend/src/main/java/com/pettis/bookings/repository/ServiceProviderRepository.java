// Searches providers.
// Feature: Services and Bookings.
package com.pettis.bookings.repository;

import com.pettis.auth.model.User;
import com.pettis.bookings.model.ProviderType;
import com.pettis.bookings.model.ServiceProvider;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Directory filters use a Specification (no "(:x is null or ...)" parameters, which PostgreSQL cannot type). */
public interface ServiceProviderRepository extends JpaRepository<ServiceProvider, Long>,
        JpaSpecificationExecutor<ServiceProvider> {

    Optional<ServiceProvider> findByUser(User user);

    @Query("select p from ServiceProvider p where p.user.id = :userId")
    Optional<ServiceProvider> findByUserId(@Param("userId") Long userId);

    /** Locks the provider row so two confirmations of the same provider cannot overlap. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ServiceProvider p where p.id = :id")
    Optional<ServiceProvider> findByIdForUpdate(@Param("id") Long id);

    @Query("select p from ServiceProvider p join fetch p.user where p.type = :type and p.active = true order by p.id")
    List<ServiceProvider> findActiveByType(@Param("type") ProviderType type, Pageable pageable);
}
