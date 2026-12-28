// Searches adoption listings.
// Feature: Pet Adoption.
package com.pettis.adoption.repository;

import com.pettis.adoption.model.AdoptionListing;
import com.pettis.adoption.model.AdoptionListingStatus;
import com.pettis.auth.model.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Browse filters use a Specification (no "(:x is null or ...)" parameters, which PostgreSQL cannot type). */
public interface AdoptionListingRepository extends JpaRepository<AdoptionListing, Long>,
        JpaSpecificationExecutor<AdoptionListing> {

    @Override
    @EntityGraph(attributePaths = "poster")
    Page<AdoptionListing> findAll(Specification<AdoptionListing> spec, Pageable pageable);

    @Query("select l from AdoptionListing l join fetch l.poster where l.id = :id")
    Optional<AdoptionListing> findWithPoster(@Param("id") Long id);

    long countByPosterAndStatusIn(User poster, Collection<AdoptionListingStatus> statuses);

    List<AdoptionListing> findByPosterOrderByCreatedAtDesc(User poster);

    // MODIFY: a simple query needs only a name:  List<AdoptionListing> findByCityIgnoreCase(String city);
}
