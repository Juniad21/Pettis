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

    List<Pet> findByOwnerOrderByCreatedAtDesc(User owner);

    Optional<Pet> findByIdAndOwner(Long id, User owner);

    @Query("select p from Pet p join fetch p.owner where p.tagCode = :tagCode")
    Optional<Pet> findByTagCodeWithOwner(@Param("tagCode") String tagCode);

    boolean existsByTagCode(String tagCode);

    long countByOwner(User owner);

    long countByOwnerAndAlertsEnabledTrue(User owner);
}
