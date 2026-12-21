// Ratings of vets.
// Feature: Tele-Vet.
package com.pettis.televet.repository;

import com.pettis.auth.model.User;
import com.pettis.televet.model.ConsultationRating;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsultationRatingRepository extends JpaRepository<ConsultationRating, Long> {

    boolean existsByConsultationId(Long consultationId);

    Optional<ConsultationRating> findByConsultationId(Long consultationId);

    @Query("select coalesce(avg(r.stars), 0.0) from ConsultationRating r where r.vet = :vet")
    Double averageForVet(@Param("vet") User vet);

    long countByVet(User vet);

    @Query("select r from ConsultationRating r join fetch r.owner where r.vet.id = :vetId"
            + " order by r.createdAt desc, r.id desc")
    List<ConsultationRating> findRecentForVet(@Param("vetId") Long vetUserId, Pageable pageable);
}
