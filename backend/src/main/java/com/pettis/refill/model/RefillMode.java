// Fixed days or worked out from daily use.
// Feature: Smart Refill.
package com.pettis.refill.model;

/** FIXED: refill every N days as typed. SMART: interval from daily usage, then learned from deliveries. */
public enum RefillMode {
    FIXED, SMART
}
