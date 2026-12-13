package com.pettis.model;

/**
 * Life cycle of an SOS request. OPEN -> ACKNOWLEDGED, RESOLVED or CANCELLED; ACKNOWLEDGED -> RESOLVED or CANCELLED.
 * RESOLVED and CANCELLED are final. The rules live in SosService.canTransition.
 */
public enum SosStatus {
    OPEN,
    ACKNOWLEDGED,
    RESOLVED,
    CANCELLED
}
