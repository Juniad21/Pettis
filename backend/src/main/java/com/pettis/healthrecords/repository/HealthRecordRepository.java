// Finds health records of one owner's pets.
// Feature: Health Records.
package com.pettis.healthrecords.repository;

import com.pettis.auth.model.User;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.healthrecords.model.RecordType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every query is scoped to the owner and fetches the pet (open-in-view is off).
 * Separate queries per filter instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null.
 */
public interface HealthRecordRepository extends JpaRepository<HealthRecord, Long> {

    /** All records of the owner's pets, newest first. */
    @Query("select r from HealthRecord r join fetch r.pet p where p.owner = :owner"
            + " order by r.recordDate desc, r.id desc")
    List<HealthRecord> findForOwner(@Param("owner") User owner);

    @Query("select r from HealthRecord r join fetch r.pet p where p.owner = :owner and r.type = :type"
            + " order by r.recordDate desc, r.id desc")
    List<HealthRecord> findForOwnerAndType(@Param("owner") User owner, @Param("type") RecordType type);

    /** Records of one pet (the caller has already checked the pet belongs to the owner). */
    @Query("select r from HealthRecord r join fetch r.pet p where p.owner = :owner and p.id = :petId"
            + " order by r.recordDate desc, r.id desc")
    List<HealthRecord> findForOwnerAndPet(@Param("owner") User owner, @Param("petId") Long petId);

    @Query("select r from HealthRecord r join fetch r.pet p where p.owner = :owner and p.id = :petId"
            + " and r.type = :type order by r.recordDate desc, r.id desc")
    List<HealthRecord> findForOwnerAndPetAndType(@Param("owner") User owner, @Param("petId") Long petId,
                                                 @Param("type") RecordType type);

    @Query("select r from HealthRecord r join fetch r.pet p where r.id = :id and p.owner = :owner")
    Optional<HealthRecord> findByIdAndOwner(@Param("id") Long id, @Param("owner") User owner);
}
