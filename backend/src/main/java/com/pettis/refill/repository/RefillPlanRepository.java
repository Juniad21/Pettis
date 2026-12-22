// Refill plans and which are due.
// Feature: Smart Refill.
package com.pettis.refill.repository;

import com.pettis.auth.model.User;
import com.pettis.marketplace.model.Product;
import com.pettis.refill.model.RefillPlan;
import com.pettis.refill.model.RefillStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Separate queries per case instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null. */
public interface RefillPlanRepository extends JpaRepository<RefillPlan, Long> {

    @Query("select p from RefillPlan p join fetch p.product where p.user = :user order by p.nextDueDate asc, p.id asc")
    List<RefillPlan> findForUser(@Param("user") User user);

    @Query("select p from RefillPlan p join fetch p.product where p.id = :id and p.user = :user")
    Optional<RefillPlan> findMine(@Param("id") Long id, @Param("user") User user);

    @Query("select p from RefillPlan p join fetch p.product where p.user = :user and p.id in :ids")
    List<RefillPlan> findMineIn(@Param("user") User user, @Param("ids") Collection<Long> ids);

    long countByUser(User user);

    Optional<RefillPlan> findFirstByUserAndProductAndPetId(User user, Product product, Long petId);

    Optional<RefillPlan> findFirstByUserAndProductAndPetIdIsNull(User user, Product product);

    @Query("select p from RefillPlan p join fetch p.product where p.user = :user and p.status = :status"
            + " and p.product.id in :productIds")
    List<RefillPlan> findForProducts(@Param("user") User user, @Param("status") RefillStatus status,
                                     @Param("productIds") Collection<Long> productIds);

    /** Plans that may need a reminder; the exact "due minus remindDaysBefore" check happens in Java. */
    @Query("select p.id from RefillPlan p where p.status = :status and p.nextDueDate <= :horizon"
            + " and (p.lastReminderForDate is null or p.lastReminderForDate <> p.nextDueDate)")
    List<Long> findReminderCandidates(@Param("status") RefillStatus status, @Param("horizon") LocalDate horizon);

    @Query("select p from RefillPlan p join fetch p.product join fetch p.user where p.id = :id")
    Optional<RefillPlan> findWithUser(@Param("id") Long id);
}
