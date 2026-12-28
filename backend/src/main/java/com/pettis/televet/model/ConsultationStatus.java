// Where a consultation stands.
// Feature: Tele-Vet.
package com.pettis.televet.model;

/** Tele-vet consultation lifecycle: REQUESTED to ACCEPTED or DECLINED, ACCEPTED to COMPLETED; the owner may cancel while REQUESTED or ACCEPTED. */
// MODIFY: a new value (at most 12 letters) also goes in CONSULTATION_STATUS of lib/careFormat.js. Remove the old check rule once:
//   alter table consultations drop constraint if exists consultations_status_check;
public enum ConsultationStatus {
    REQUESTED, ACCEPTED, DECLINED, COMPLETED, CANCELLED
}
