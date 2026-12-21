// Help offers on SOS requests.
// Feature: Emergency SOS.
package com.pettis.sos.repository;

import com.pettis.auth.model.User;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Offers to help with SOS requests. Every read fetches the helper (open-in-view is off). */
public interface SosOfferRepository extends JpaRepository<SosOffer, Long> {

    /** All offers on one request, oldest first. */
    @Query("select o from SosOffer o join fetch o.helper where o.sosRequest.id = :requestId"
            + " order by o.createdAt asc, o.id asc")
    List<SosOffer> findForRequest(@Param("requestId") Long requestId);

    /** One offer, only if it belongs to that request. */
    @Query("select o from SosOffer o join fetch o.helper join fetch o.sosRequest s"
            + " where o.id = :offerId and s.id = :requestId")
    Optional<SosOffer> findByIdAndRequestId(@Param("offerId") Long offerId, @Param("requestId") Long requestId);

    /** The helper's offers with their requests, newest first ("My offers"). */
    @Query("select o from SosOffer o join fetch o.sosRequest s join fetch s.pet join fetch s.owner"
            + " where o.helper = :helper order by o.createdAt desc, o.id desc")
    List<SosOffer> findForHelper(@Param("helper") User helper);

    /** Rows of [requestId, count] for the offers in the given statuses (requests without offers are absent). */
    @Query("select o.sosRequest.id, count(o) from SosOffer o where o.sosRequest.id in :ids"
            + " and o.status in :statuses group by o.sosRequest.id")
    List<Object[]> countByRequestIds(@Param("ids") Collection<Long> ids,
                                     @Param("statuses") Collection<SosOfferStatus> statuses);

    /** Which of these requests the helper has an offer on in the given statuses. */
    @Query("select distinct o.sosRequest.id from SosOffer o where o.helper = :helper and o.sosRequest.id in :ids"
            + " and o.status in :statuses")
    List<Long> requestIdsOfferedBy(@Param("helper") User helper, @Param("ids") Collection<Long> ids,
                                   @Param("statuses") Collection<SosOfferStatus> statuses);
}
