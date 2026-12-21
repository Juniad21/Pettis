// Services and prices of a provider.
// Feature: Services and Bookings.
package com.pettis.bookings.repository;

import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {

    List<ServiceOffering> findByProviderOrderByCreatedAtAsc(ServiceProvider provider);

    List<ServiceOffering> findByProviderAndActiveTrueOrderByNameAsc(ServiceProvider provider);

    Optional<ServiceOffering> findByIdAndProvider(Long id, ServiceProvider provider);

    long countByProviderAndActiveTrue(ServiceProvider provider);

    long countByProvider(ServiceProvider provider);

    /** Lowest active price per provider: rows of [providerId, minPrice]. */
    @Query("select o.provider.id, min(o.price) from ServiceOffering o where o.provider.id in :ids"
            + " and o.active = true and o.price is not null group by o.provider.id")
    List<Object[]> minPrices(@Param("ids") Collection<Long> ids);
}
