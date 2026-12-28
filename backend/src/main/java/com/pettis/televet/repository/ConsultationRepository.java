// Consultations of an owner or a vet.
// Feature: Tele-Vet.
package com.pettis.televet.repository;

import com.pettis.auth.model.User;
import com.pettis.televet.model.Consultation;
import com.pettis.televet.model.ConsultationStatus;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Separate queries per filter instead of "(:x is null or ...)", which PostgreSQL cannot type when x is null. */
public interface ConsultationRepository extends JpaRepository<Consultation, Long> {

    // "join fetch" loads the pet, the owner and the vet in the same SQL query
    @Query("select c from Consultation c join fetch c.pet join fetch c.owner join fetch c.vet where c.id = :id")
    Optional<Consultation> findDetail(@Param("id") Long id);

    long countByOwnerAndVetAndStatusIn(User owner, User vet, Collection<ConsultationStatus> statuses);

    @Query(value = "select c from Consultation c join fetch c.pet join fetch c.owner join fetch c.vet"
            + " where c.owner = :user order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from Consultation c where c.owner = :user")
    Page<Consultation> findForOwner(@Param("user") User user, Pageable pageable);

    @Query(value = "select c from Consultation c join fetch c.pet join fetch c.owner join fetch c.vet"
            + " where c.owner = :user and c.status = :status order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from Consultation c where c.owner = :user and c.status = :status")
    Page<Consultation> findForOwnerAndStatus(@Param("user") User user, @Param("status") ConsultationStatus status,
                                             Pageable pageable);

    @Query(value = "select c from Consultation c join fetch c.pet join fetch c.owner join fetch c.vet"
            + " where c.vet = :user order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from Consultation c where c.vet = :user")
    Page<Consultation> findForVet(@Param("user") User user, Pageable pageable);

    @Query(value = "select c from Consultation c join fetch c.pet join fetch c.owner join fetch c.vet"
            + " where c.vet = :user and c.status = :status order by c.updatedAt desc, c.id desc",
            countQuery = "select count(c) from Consultation c where c.vet = :user and c.status = :status")
    Page<Consultation> findForVetAndStatus(@Param("user") User user, @Param("status") ConsultationStatus status,
                                           Pageable pageable);

    /** Bulk updates on purpose: reading a chat must not bump updatedAt (the list is sorted by activity). */
    @Modifying
    @Query("update Consultation c set c.ownerLastReadId = :mid where c.id = :id")
    int setOwnerLastRead(@Param("id") Long id, @Param("mid") Long messageId);

    @Modifying
    @Query("update Consultation c set c.vetLastReadId = :mid where c.id = :id")
    int setVetLastRead(@Param("id") Long id, @Param("mid") Long messageId);

    // MODIFY: a simple query needs only a name, e.g.  long countByVetAndOwner(User vet, User owner);
    long countByVetAndStatus(User vet, ConsultationStatus status);

    long countByOwnerAndStatus(User owner, ConsultationStatus status);
}
