// Searches lost and found reports.
// Feature: Lost and Found.
package com.pettis.lostfound.repository;

import com.pettis.auth.model.User;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Lost &amp; Found reports (Module 2). List queries do not fetch the reporter: list items only need the
 * reporter id, which a lazy proxy returns without loading. Detail queries join fetch it (open-in-view is off).
 */
public interface PetReportRepository extends JpaRepository<PetReport, Long>, JpaSpecificationExecutor<PetReport> {

    /** Any report, with its reporter loaded for the detail page. */
    @Query("select r from PetReport r join fetch r.reporter where r.id = :id")
    Optional<PetReport> findByIdWithReporter(@Param("id") Long id);

    /** Only when the user is the reporter. Someone else's report is "not found" (404). */
    @Query("select r from PetReport r join fetch r.reporter where r.id = :id and r.reporter = :reporter")
    Optional<PetReport> findByIdAndReporter(@Param("id") Long id, @Param("reporter") User reporter);

    @Query("select r from PetReport r where r.reporter = :reporter order by r.createdAt desc, r.id desc")
    List<PetReport> findMine(@Param("reporter") User reporter);

    // MODIFY: Spring builds the SQL from the name, so a new query is one line:
    //   List<PetReport> findByReporterAndStatusOrderByCreatedAtDesc(User reporter, PetReportStatus status);
    long countByReporterAndStatus(User reporter, PetReportStatus status);

    /** QR link: reports of one pet with a type and status, newest first (one OPEN MISSING per pet). */
    List<PetReport> findByPetIdAndTypeAndStatusOrderByCreatedAtDesc(Long petId, PetReportType type,
                                                                    PetReportStatus status);

    /** Match candidates: other open reports of the opposite type and the same species. */
    @Query("select r from PetReport r where r.type = :type and r.status = :status"
            + " and lower(r.species) = lower(:species) and r.id <> :excludeId order by r.createdAt desc")
    List<PetReport> findMatchCandidates(@Param("type") PetReportType type, @Param("status") PetReportStatus status,
                                        @Param("species") String species, @Param("excludeId") Long excludeId,
                                        Pageable pageable);
}
