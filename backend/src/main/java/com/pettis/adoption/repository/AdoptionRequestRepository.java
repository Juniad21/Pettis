// Requests to adopt.
// Feature: Pet Adoption.
package com.pettis.adoption.repository;

import com.pettis.adoption.model.AdoptionRequest;
import com.pettis.adoption.model.AdoptionRequestStatus;
import com.pettis.auth.model.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdoptionRequestRepository extends JpaRepository<AdoptionRequest, Long> {

    // "join fetch" loads the listing and the people in the same SQL query
    @Query("select r from AdoptionRequest r join fetch r.listing l join fetch l.poster join fetch r.requester"
            + " where r.id = :id")
    Optional<AdoptionRequest> findDetail(@Param("id") Long id);

    @Query("select r from AdoptionRequest r join fetch r.requester where r.listing.id = :listingId"
            + " order by r.createdAt desc, r.id desc")
    List<AdoptionRequest> findForListing(@Param("listingId") Long listingId);

    @Query("select r from AdoptionRequest r join fetch r.requester where r.listing.id = :listingId"
            + " and r.status = :status")
    List<AdoptionRequest> findForListingAndStatus(@Param("listingId") Long listingId,
                                                  @Param("status") AdoptionRequestStatus status);

    @Query("select r from AdoptionRequest r join fetch r.listing l join fetch l.poster where r.requester = :user"
            + " order by r.createdAt desc, r.id desc")
    List<AdoptionRequest> findSentBy(@Param("user") User user);

    Optional<AdoptionRequest> findByListingIdAndRequesterId(Long listingId, Long requesterId);

    // MODIFY: a count or a search by one field needs only a name:  long countByListingId(Long listingId);
    long countByRequesterAndStatus(User requester, AdoptionRequestStatus status);

    /** Rows are [listingId, count]. */
    @Query("select r.listing.id, count(r) from AdoptionRequest r where r.listing.id in :ids and r.status = :status"
            + " group by r.listing.id")
    List<Object[]> countByListingsAndStatus(@Param("ids") Collection<Long> listingIds,
                                            @Param("status") AdoptionRequestStatus status);
}
