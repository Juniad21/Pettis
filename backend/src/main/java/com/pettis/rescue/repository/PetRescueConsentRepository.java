// An owner's privacy choice per pet.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.repository;

import com.pettis.rescue.model.PetRescueConsent;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PetRescueConsentRepository extends JpaRepository<PetRescueConsent, Long> {

    Optional<PetRescueConsent> findByPetId(Long petId);

    List<PetRescueConsent> findByPetIdIn(Collection<Long> petIds);
}
