// The logged-in user behind a real-time connection.
// Feature: Shared code.
package com.pettis.common.security;

import java.security.Principal;

/**
 * The user behind a STOMP session, set on CONNECT from the JWT. The name is the user id, so
 * convertAndSendToUser(id, "/queue/...") reaches every session of that user. Never holds an email.
 */
public record StompPrincipal(Long userId, String displayName) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(userId);
    }
}
