// Past refills of a plan.
// Feature: Smart Refill.
package com.pettis.refill.repository;

import com.pettis.refill.model.RefillHistory;
import com.pettis.refill.model.RefillPlan;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefillHistoryRepository extends JpaRepository<RefillHistory, Long> {

    List<RefillHistory> findByPlanOrderByDeliveredAtAscIdAsc(RefillPlan plan);

    boolean existsByPlanAndOrderId(RefillPlan plan, Long orderId);

    @Query("select h.plan.id, count(h) from RefillHistory h where h.plan.id in :ids group by h.plan.id")
    List<Object[]> countByPlanIds(@Param("ids") Collection<Long> ids);
}
