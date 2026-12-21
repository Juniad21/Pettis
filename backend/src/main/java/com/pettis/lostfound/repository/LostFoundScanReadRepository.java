// Reads tag scans for the lost pet page.
// Feature: Lost and Found.
package com.pettis.lostfound.repository;

import com.pettis.petid.model.ScanAlert;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * READ-ONLY view of the Smart Pet ID scan records (scan_alerts) for the Lost &amp; Found link.
 * It extends the bare Repository marker, so it has no save or delete methods: the scan flow stays owned by
 * ScanService and ScanAlertRepository, which are not changed. "PetId" resolves to ScanAlert.pet.id.
 */
public interface LostFoundScanReadRepository extends Repository<ScanAlert, Long> {

    /** Scans of one pet at or after a time, newest first (at most 200, for the activity timeline). */
    List<ScanAlert> findTop200ByPetIdAndScannedAtGreaterThanEqualOrderByScannedAtDesc(Long petId, Instant from);

    /** The newest scan of one pet (for the follow-up reminder's "latest activity"). */
    Optional<ScanAlert> findFirstByPetIdOrderByScannedAtDesc(Long petId);

    /** True when the pet's tag was scanned at or after a time (for the default resolved reason). */
    boolean existsByPetIdAndScannedAtGreaterThanEqual(Long petId, Instant from);
}
