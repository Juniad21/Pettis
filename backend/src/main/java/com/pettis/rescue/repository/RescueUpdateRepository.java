// Progress notes of a case.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.rescue.model.RescueUpdate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RescueUpdateRepository extends JpaRepository<RescueUpdate, Long> {

    @Query("select u from RescueUpdate u join fetch u.author join fetch u.rescueCase c where c.id in :ids"
            + " order by u.createdAt asc, u.id asc")
    List<RescueUpdate> findForCases(@Param("ids") Collection<Long> caseIds);
}
