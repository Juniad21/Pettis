// Where a consultation stands.
// Feature: Tele-Vet.
package com.pettis.televet.model;

/** Tele-vet consultation lifecycle: REQUESTED to ACCEPTED or DECLINED, ACCEPTED to COMPLETED; the owner may cancel while REQUESTED or ACCEPTED. */
public enum ConsultationStatus {
    REQUESTED, ACCEPTED, DECLINED, COMPLETED, CANCELLED
}
