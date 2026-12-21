// Where a booking stands.
// Feature: Services and Bookings.
package com.pettis.bookings.model;

/** REQUESTED -> CONFIRMED or DECLINED; CONFIRMED -> COMPLETED or CANCELLED; REQUESTED -> CANCELLED by the owner. */
public enum BookingStatus {
    REQUESTED, CONFIRMED, DECLINED, COMPLETED, CANCELLED
}
