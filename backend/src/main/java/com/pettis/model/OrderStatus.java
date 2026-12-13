package com.pettis.model;

/** Life cycle of a marketplace order: PLACED, then CONFIRMED, then DELIVERED; CANCELLED only while PLACED. */
public enum OrderStatus {
    PLACED, CONFIRMED, DELIVERED, CANCELLED
}
