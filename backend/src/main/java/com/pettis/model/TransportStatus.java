package com.pettis.model;

/** REQUESTED -> ACCEPTED -> COMPLETED; REQUESTED or ACCEPTED -> CANCELLED; REQUESTED -> EXPIRED (scheduled). */
public enum TransportStatus {
    REQUESTED, ACCEPTED, COMPLETED, CANCELLED, EXPIRED
}
