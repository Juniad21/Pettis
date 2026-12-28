// Finds pets by owner or tag code.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.repository;

import com.pettis.auth.model.User;
import com.pettis.petid.model.Pet;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PetRepository extends JpaRepository<Pet, Long> {

    // Spring builds the SQL from the method name. save, delete and findById come from JpaRepository.
    List<Pet> findByOwnerOrderByCreatedAtDesc(User owner);

    // Empty for someone else's pet, so the service answers 404.
    Optional<Pet> findByIdAndOwner(Long id, User owner);

    @Query("select p from Pet p join fetch p.owner where p.tagCode = :tagCode")
    Optional<Pet> findByTagCodeWithOwner(@Param("tagCode") String tagCode);

    boolean existsByTagCode(String tagCode);

    long countByOwner(User owner);

    long countByOwnerAndAlertsEnabledTrue(User owner);

    // MODIFY: a new query is one line. For longer ones use @Query with class and field names, not table names.
    //   List<Pet> findByOwnerAndSpeciesIgnoreCase(User owner, String species);
}
