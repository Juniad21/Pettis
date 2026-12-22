// Where a ride request stands.
// Feature: Pet Transport.
package com.pettis.transport.model;

/** REQUESTED -> ACCEPTED -> COMPLETED; REQUESTED or ACCEPTED -> CANCELLED; REQUESTED -> EXPIRED (scheduled). */
public enum TransportStatus {
    REQUESTED, ACCEPTED, COMPLETED, CANCELLED, EXPIRED
}
