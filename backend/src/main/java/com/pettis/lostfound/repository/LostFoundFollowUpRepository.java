// Finds open missing reports that need a reminder.
// Feature: Lost and Found.
package com.pettis.lostfound.repository;

import com.pettis.auth.model.User;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Extra Lost &amp; Found report queries for the QR link (missing badge and 3-day follow-up), kept apart from
 * PetReportRepository. The reporter is join fetched because the follow-up job runs outside a request.
 */
public interface LostFoundFollowUpRepository extends Repository<PetReport, Long> {

    @Query("select r from PetReport r join fetch r.reporter where r.type = :type and r.status = :status"
            + " and r.createdAt < :before order by r.createdAt asc")
    List<PetReport> findByTypeAndStatusCreatedBefore(@Param("type") PetReportType type,
                                                     @Param("status") PetReportStatus status,
                                                     @Param("before") Instant before);

    @Query("select r from PetReport r join fetch r.reporter where r.reporter = :reporter and r.type = :type"
            + " and r.status = :status order by r.createdAt asc")
    List<PetReport> findByReporterAndTypeAndStatus(@Param("reporter") User reporter,
                                                   @Param("type") PetReportType type,
                                                   @Param("status") PetReportStatus status);

    /** Ids of the reporter's pets that have a report of this type and status (the MISSING badge). */
    @Query("select distinct r.petId from PetReport r where r.reporter = :reporter and r.type = :type"
            + " and r.status = :status and r.petId is not null")
    List<Long> findPetIdsByReporterAndTypeAndStatus(@Param("reporter") User reporter,
                                                    @Param("type") PetReportType type,
                                                    @Param("status") PetReportStatus status);

    /** Sets only lastFollowUpAt, so a reminder never overwrites the owner's edits or bumps updatedAt. */
    @Modifying
    @Transactional
    @Query("update PetReport r set r.lastFollowUpAt = :at where r.id = :id")
    int markFollowedUp(@Param("id") Long id, @Param("at") Instant at);
}
