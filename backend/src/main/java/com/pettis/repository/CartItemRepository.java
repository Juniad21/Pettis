package com.pettis.repository;

import com.pettis.model.CartItem;
import com.pettis.model.Product;
import com.pettis.model.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @Query("select c from CartItem c join fetch c.product where c.user = :user order by c.createdAt asc, c.id asc")
    List<CartItem> findForUser(@Param("user") User user);

    Optional<CartItem> findByUserAndProduct(User user, Product product);

    long countByUser(User user);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from CartItem c where c.user = :user")
    int deleteForUser(@Param("user") User user);
}
