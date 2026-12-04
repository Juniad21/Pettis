package com.pettis.repository;

import com.pettis.model.Pet;
import com.pettis.model.User;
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
