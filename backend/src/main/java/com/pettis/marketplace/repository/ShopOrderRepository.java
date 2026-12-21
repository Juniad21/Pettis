// Orders of one user.
// Feature: Marketplace.
package com.pettis.marketplace.repository;

import com.pettis.auth.model.User;
import com.pettis.marketplace.model.ShopOrder;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long> {

    Optional<ShopOrder> findByIdAndUser(Long id, User user);

    /** Locks the order row so a cancel and an advance cannot both change it (and restore stock twice). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ShopOrder o where o.id = :id and o.user = :user")
    Optional<ShopOrder> findMineForUpdate(@Param("id") Long id, @Param("user") User user);

    @Query(value = "select o from ShopOrder o where o.user = :user order by o.createdAt desc, o.id desc",
            countQuery = "select count(o) from ShopOrder o where o.user = :user")
    Page<ShopOrder> findForUser(@Param("user") User user, Pageable pageable);
}
