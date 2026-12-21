// Where a blood request stands.
// Feature: Blood Donors.
package com.pettis.blooddonors.model;

/** OPEN until the requester fulfils or cancels it, or BloodRequestExpiryJob expires it after neededBy. */
public enum BloodRequestStatus {
    OPEN,
    FULFILLED,
    CANCELLED,
    EXPIRED
}
