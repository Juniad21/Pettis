package com.pettis.model;

/** Tele-vet consultation lifecycle: REQUESTED to ACCEPTED or DECLINED, ACCEPTED to COMPLETED; the owner may cancel while REQUESTED or ACCEPTED. */
public enum ConsultationStatus {
    REQUESTED, ACCEPTED, DECLINED, COMPLETED, CANCELLED
}
