package com.pettis.model;

/** How urgent an SOS request is, most urgent first. CRITICAL also sends an ntfy push to the owner. */
public enum SosUrgency {
    CRITICAL,
    HIGH,
    MEDIUM
}
