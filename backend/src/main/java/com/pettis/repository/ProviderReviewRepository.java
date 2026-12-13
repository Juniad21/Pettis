package com.pettis.repository;

import com.pettis.model.ProviderReview;
import com.pettis.model.ServiceProvider;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProviderReviewRepository extends JpaRepository<ProviderReview, Long> {

    boolean existsByBookingId(Long bookingId);

    @Query("select r from ProviderReview r where r.booking.id in :ids")
    List<ProviderReview> findForBookings(@Param("ids") Collection<Long> bookingIds);

    @Query("select r from ProviderReview r join fetch r.owner where r.provider.id = :providerId"
            + " order by r.createdAt desc, r.id desc")
    List<ProviderReview> findRecentForProvider(@Param("providerId") Long providerId, Pageable pageable);

    @Query("select avg(r.stars) from ProviderReview r where r.provider = :provider")
    Double averageForProvider(@Param("provider") ServiceProvider provider);

    long countByProvider(ServiceProvider provider);
}
