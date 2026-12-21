// Answers of donors.
// Feature: Blood Donors.
package com.pettis.blooddonors.repository;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.model.BloodResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BloodResponseRepository extends JpaRepository<BloodResponse, Long> {

    String FETCH = "select x from BloodResponse x join fetch x.request r join fetch r.requester"
            + " join fetch x.donorProfile d join fetch d.pet join fetch d.owner";

    @Query(FETCH + " where x.id = :id")
    Optional<BloodResponse> findDetail(@Param("id") Long id);

    @Query(FETCH + " where r.id in :ids order by x.createdAt asc, x.id asc")
    List<BloodResponse> findForRequests(@Param("ids") Collection<Long> requestIds);

    @Query(FETCH + " where r.id = :requestId and d.id = :donorId")
    Optional<BloodResponse> findForRequestAndDonor(@Param("requestId") Long requestId,
                                                   @Param("donorId") Long donorProfileId);

    /** Responses and invitations of the owner's donor pets, newest first. */
    @Query(FETCH + " where d.owner = :owner order by x.createdAt desc, x.id desc")
    List<BloodResponse> findForDonorOwner(@Param("owner") User owner);

    @Query(FETCH + " where d.owner = :owner and r.id in :ids order by x.createdAt asc, x.id asc")
    List<BloodResponse> findForDonorOwnerAndRequests(@Param("owner") User owner,
                                                     @Param("ids") Collection<Long> requestIds);
}
