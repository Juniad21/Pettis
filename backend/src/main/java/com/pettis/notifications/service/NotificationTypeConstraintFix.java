// Updates the database rule that lists the notification types.
// Feature: Notifications.
package com.pettis.notifications.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Module 3 added NotificationType values (CONSULTATION_*, ADOPTION_*, and for services and transport
 * BOOKING_REQUEST, BOOKING_UPDATE, TRANSPORT_REQUEST, TRANSPORT_UPDATE, and for the marketplace and Smart Refill
 * ORDER_UPDATE and REFILL_DUE, and for Play & Challenges BADGE_EARNED, and for blood donors, rescue and foster care
 * BLOOD_REQUEST, BLOOD_RESPONSE, RESCUE_UPDATE, FOSTER_UPDATE and PET_SCAN_ACCESS, and for Pet Face Match
 * PET_MATCH_FOUND and PET_MATCH_UPDATE). Hibernate 6 creates a CHECK
 * constraint listing the enum names when it first creates the table, and ddl-auto=update never widens it, so inserts
 * with the new values would fail. This drops that constraint at startup (the column is still written only from
 * the Java enum), which covers every value added since. The entity's table is "notifications", so the constraint
 * of that name is dropped as well. Errors are logged and ignored, so startup never breaks.
 */
@Component
public class NotificationTypeConstraintFix {

    private static final Logger log = LoggerFactory.getLogger(NotificationTypeConstraintFix.class);

    private final JdbcTemplate jdbc;

    public NotificationTypeConstraintFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Order(1) // before the demo data, which uses the new values
    @EventListener(ApplicationReadyEvent.class)
    public void dropOutdatedCheck() {
        try {
            jdbc.execute("alter table if exists user_notifications drop constraint if exists user_notifications_type_check");
        } catch (Exception e) {
            log.warn("Could not relax user_notifications.type check constraint: {}", e.getMessage());
        }
        try {
            jdbc.execute("alter table notifications drop constraint if exists notifications_type_check");
        } catch (Exception e) {
            log.warn("Could not relax notifications.type check constraint: {}", e.getMessage());
        }
    }
}
