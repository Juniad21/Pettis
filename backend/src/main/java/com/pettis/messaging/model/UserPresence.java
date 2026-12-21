// When a person was last seen.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Online status and last-seen time of a user, updated on WebSocket connect, disconnect and a 30 second heartbeat.
 * The primary key is the user id (plain column, no foreign key), so presence never blocks deleting an account.
 */
@Entity
@Table(name = "user_presence")
@Getter
@Setter
@NoArgsConstructor
public class UserPresence {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private boolean online;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;
}
