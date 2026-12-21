// Volunteer profiles.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VolunteerProfileRepository extends JpaRepository<VolunteerProfile, Long> {

    @Query("select v from VolunteerProfile v join fetch v.user where v.user.id = :userId")
    Optional<VolunteerProfile> findByUserId(@Param("userId") Long userId);

    /** Volunteers with the status, except one user (the reporter), for "who to notify". */
    @Query("select v from VolunteerProfile v join fetch v.user u where v.status = :status and u.id <> :excludeId"
            + " order by v.id asc")
    List<VolunteerProfile> findByStatusExcept(@Param("status") VolunteerStatus status,
                                              @Param("excludeId") Long excludeId, Pageable pageable);

    @Query("select v from VolunteerProfile v join fetch v.user u where v.status = :status and v.canFoster = true"
            + " and u.id <> :excludeId and lower(v.city) = :city order by v.id asc")
    List<VolunteerProfile> findFostersInCity(@Param("status") VolunteerStatus status,
                                             @Param("excludeId") Long excludeId, @Param("city") String city,
                                             Pageable pageable);
}
