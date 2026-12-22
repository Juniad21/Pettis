// Every kind of notification.
// Feature: Notifications.
package com.pettis.notifications.model;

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
    BADGE_EARNED,
    // Module 3 (Pronoy): blood donors, rescue, foster care and volunteer tag scans
    BLOOD_REQUEST,
    BLOOD_RESPONSE,
    RESCUE_UPDATE,
    FOSTER_UPDATE,
    PET_SCAN_ACCESS,
    // Events that used to be a phone push only: now they also show in the bell and by email
    PET_SCANNED,
    SOS_UPDATE,
    LOST_FOUND_UPDATE,
    POST_ACTIVITY,
    WELCOME,
    // Pet Face Match: a possible match for an owner, and the owner's answer for the finder
    PET_MATCH_FOUND,
    PET_MATCH_UPDATE
}
