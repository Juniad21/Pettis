// How urgent a request is.
// Feature: Emergency SOS.
package com.pettis.sos.model;

/** How urgent an SOS request is, most urgent first. CRITICAL also sends an ntfy push to the owner. */
public enum SosUrgency {
    CRITICAL,
    HIGH,
    MEDIUM
}
