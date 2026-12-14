package com.pettis.model;

/** Kinds of entries in the in-app notification bar (the bell). Stored by name. */
public enum NotificationType {
    MESSAGE,
    COMMUNITY_MESSAGE,
    MENTION,
    NEW_REPLY,
    MEMBER_JOINED,
    SYSTEM,
    CONSULTATION_REQUEST,
    CONSULTATION_UPDATE,
    CONSULTATION_MESSAGE,
    ADOPTION_REQUEST,
    ADOPTION_UPDATE,
    BOOKING_REQUEST,
    BOOKING_UPDATE,
    TRANSPORT_REQUEST,
    TRANSPORT_UPDATE,
    // Module 3 (Anik): marketplace orders and Smart Refill reminders
    ORDER_UPDATE,
    REFILL_DUE,
    // Module 3 (Moune): Play & Challenges badges
    BADGE_EARNED
}
