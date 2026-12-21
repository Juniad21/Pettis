// Why a report was closed.
// Feature: Lost and Found.
package com.pettis.lostfound.model;

/**
 * Why a Lost &amp; Found report was resolved (QR + Lost &amp; Found link). Stored as text in pet_reports.resolved_reason.
 * FOUND_VIA_QR_SCAN is the default when the pet's tag was scanned, or a finder wrote in, after the report was created.
 */
public enum LostFoundResolvedReason {
    FOUND_VIA_QR_SCAN, FOUND_OTHER_WAY, NO_LONGER_MISSING
}
