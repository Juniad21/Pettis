// Finds the scans of an owner's pets.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.repository;

import com.pettis.auth.model.User;
import com.pettis.petid.model.AlertStatus;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScanAlertRepository extends JpaRepository<ScanAlert, Long> {

    @Query("select a from ScanAlert a join fetch a.pet p where p.owner = :owner order by a.scannedAt desc")
    List<ScanAlert> findRecentByOwner(@Param("owner") User owner, Pageable pageable);

    @Query("select a from ScanAlert a join fetch a.pet p where a.id = :id and p.owner = :owner")
    Optional<ScanAlert> findByIdAndPetOwner(@Param("id") Long id, @Param("owner") User owner);

    Optional<ScanAlert> findFirstByPetOrderByScannedAtDesc(Pet pet);

    long countByPet(Pet pet);

    @Query("select count(a) from ScanAlert a where a.pet.owner = :owner and a.scannedAt >= :since")
    long countByOwnerSince(@Param("owner") User owner, @Param("since") Instant since);

    @Query("select count(a) from ScanAlert a where a.pet.owner = :owner and a.status = :status")
    long countByOwnerAndStatus(@Param("owner") User owner, @Param("status") AlertStatus status);
}
