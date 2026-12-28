// Searches vets.
// Feature: Tele-Vet.
package com.pettis.televet.repository;

import com.pettis.auth.model.User;
import com.pettis.televet.model.VetProfile;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Directory filters use a Specification (no "(:x is null or ...)" parameters, which PostgreSQL cannot type). */
public interface VetProfileRepository extends JpaRepository<VetProfile, Long>, JpaSpecificationExecutor<VetProfile> {

    Optional<VetProfile> findByUser(User user);

    @Query("select v from VetProfile v join fetch v.user u where u.id = :userId")
    Optional<VetProfile> findByUserIdWithUser(@Param("userId") Long userId);

    @Override
    @EntityGraph(attributePaths = "user")
    Page<VetProfile> findAll(Specification<VetProfile> spec, Pageable pageable);

    // MODIFY: a simple query needs only a name:  long countByAvailableTrue();
}
