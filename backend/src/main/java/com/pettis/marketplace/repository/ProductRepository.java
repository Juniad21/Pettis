// Searches products.
// Feature: Marketplace.
package com.pettis.marketplace.repository;

import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ProductCategory;
import com.pettis.marketplace.model.ProductPetType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Browsing uses a Specification (no "(:x is null or ...)" queries, which PostgreSQL cannot type). */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByIdAndActiveTrue(Long id);

    boolean existsBySlug(String slug);

    @Query("select p.category, count(p) from Product p where p.active = true group by p.category")
    List<Object[]> countActiveByCategory();

    List<Product> findByCategoryAndActiveTrueAndIdNot(ProductCategory category, Long id, Pageable pageable);

    List<Product> findByPetTypeAndActiveTrue(ProductPetType petType, Pageable pageable);

    /** Atomic: 1 when the stock covered the quantity and was decremented, 0 otherwise. */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock - :q where p.id = :id and p.stock >= :q")
    int decrementStock(@Param("id") Long id, @Param("q") int quantity);

    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock + :q where p.id = :id")
    int restoreStock(@Param("id") Long id, @Param("q") int quantity);
}
