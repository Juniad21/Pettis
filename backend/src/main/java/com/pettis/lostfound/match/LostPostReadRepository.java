// Reads lost reports for photo matching.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Read only, and kept apart from PetReportRepository so the existing feature stays as it is. */
public interface LostPostReadRepository extends Repository<PetReport, Long> {

    @Query("select r from PetReport r where r.type = :type and r.status = :status and r.reporter.id <> :userId"
            + " order by r.createdAt desc, r.id desc")
    List<PetReport> findNewestOfOthers(@Param("type") PetReportType type, @Param("status") PetReportStatus status,
                                       @Param("userId") Long userId, Pageable pageable);

    /** Reports that have no saved traits yet, newest first. */
    @Query("select r from PetReport r where r.type = :type and r.status = :status and not exists"
            + " (select p.id from PetTraitProfile p where p.sourceType = :sourceType and p.sourceId = r.id)"
            + " order by r.createdAt desc, r.id desc")
    List<PetReport> findWithoutProfile(@Param("type") PetReportType type, @Param("status") PetReportStatus status,
                                       @Param("sourceType") SourceType sourceType, Pageable pageable);
}
