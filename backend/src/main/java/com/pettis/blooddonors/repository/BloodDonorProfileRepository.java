// Searches donors.
// Feature: Blood Donors.
package com.pettis.blooddonors.repository;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.model.BloodDonorProfile;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.petid.model.Pet;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Separate queries per filter instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null. */
public interface BloodDonorProfileRepository extends JpaRepository<BloodDonorProfile, Long> {

    String FETCH = "select d from BloodDonorProfile d join fetch d.pet join fetch d.owner";

    @Query(FETCH + " where d.owner = :owner order by d.createdAt desc, d.id desc")
    List<BloodDonorProfile> findMine(@Param("owner") User owner);

    @Query(FETCH + " where d.id = :id and d.owner = :owner")
    Optional<BloodDonorProfile> findByIdAndOwner(@Param("id") Long id, @Param("owner") User owner);

    @Query(FETCH + " where d.id = :id")
    Optional<BloodDonorProfile> findDetail(@Param("id") Long id);

    boolean existsByPet(Pet pet);

    long countByOwner(User owner);

    /** Available donors of other owners with one of the blood types, newest first. */
    @Query(FETCH + " where d.species = :species and d.bloodType in :types and d.available = true"
            + " and d.owner.id <> :viewerId order by d.createdAt desc, d.id desc")
    List<BloodDonorProfile> findCandidates(@Param("species") BloodSpecies species,
                                           @Param("types") Collection<String> types,
                                           @Param("viewerId") Long viewerId, Pageable pageable);

    @Query(FETCH + " where d.species = :species and d.bloodType in :types and d.available = true"
            + " and d.owner.id <> :viewerId and lower(d.city) like :city order by d.createdAt desc, d.id desc")
    List<BloodDonorProfile> findCandidatesInCity(@Param("species") BloodSpecies species,
                                                 @Param("types") Collection<String> types,
                                                 @Param("viewerId") Long viewerId, @Param("city") String cityLike,
                                                 Pageable pageable);
}
