// Updates the database rule that lists the allowed account types.
// Feature: Accounts and login.
package com.pettis.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Module 3 (Zarif) added AccountRole.PROVIDER. Hibernate 6 creates a CHECK constraint listing the enum names when it
 * first creates users.role, and ddl-auto=update never widens it, so saving a PROVIDER account would fail. Same
 * approach as NotificationTypeConstraintFix: drop that one constraint at startup (the column is still written only
 * from the Java enum). Runs before the other ready listeners (such as the demo seeder). Errors are logged and
 * ignored, so startup never breaks.
 */
@Component
public class AccountRoleConstraintFix {

    private static final Logger log = LoggerFactory.getLogger(AccountRoleConstraintFix.class);

    private final JdbcTemplate jdbc;

    public AccountRoleConstraintFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void dropOutdatedCheck() {
        try {
            jdbc.execute("alter table users drop constraint if exists users_role_check");
        } catch (Exception e) {
            log.warn("Could not relax users.role check constraint: {}", e.getMessage());
        }
    }
}
