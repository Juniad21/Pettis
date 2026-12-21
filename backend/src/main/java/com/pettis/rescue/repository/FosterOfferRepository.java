// Offers to foster.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.auth.model.User;
import com.pettis.rescue.model.FosterOffer;
import com.pettis.rescue.model.FosterOfferStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FosterOfferRepository extends JpaRepository<FosterOffer, Long> {

    String FETCH = "select o from FosterOffer o join fetch o.fosterRequest f join fetch f.poster"
            + " join fetch o.volunteer";

    @Query(FETCH + " where o.id = :id")
    Optional<FosterOffer> findDetail(@Param("id") Long id);

    @Query(FETCH + " where f.id = :requestId order by o.createdAt asc, o.id asc")
    List<FosterOffer> findForRequest(@Param("requestId") Long requestId);

    @Query(FETCH + " where o.volunteer = :volunteer order by o.createdAt desc, o.id desc")
    List<FosterOffer> findForVolunteer(@Param("volunteer") User volunteer);

    long countByVolunteerAndStatus(User volunteer, FosterOfferStatus status);
}
