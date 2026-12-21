// Where a case stands.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.model;

/** OPEN -> CLAIMED -> IN_PROGRESS -> RESOLVED; a release puts a claimed case back to OPEN. CLOSED is final. */
public enum RescueStatus {
    OPEN,
    CLAIMED,
    IN_PROGRESS,
    RESOLVED,
    CLOSED
}
