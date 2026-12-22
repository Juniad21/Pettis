// Where an order stands.
// Feature: Marketplace.
package com.pettis.marketplace.model;

/** Life cycle of a marketplace order: PLACED, then CONFIRMED, then DELIVERED; CANCELLED only while PLACED. */
public enum OrderStatus {
    PLACED, CONFIRMED, DELIVERED, CANCELLED
}
