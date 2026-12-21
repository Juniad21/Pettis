// How far a member has read.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * How far a member has read a community's group chat (for unread counts). Plain id columns, no foreign keys, so it
 * never blocks deleting a community or a user; stale rows are harmless.
 */
@Entity
@Table(name = "community_chat_reads",
        uniqueConstraints = @UniqueConstraint(name = "uq_community_chat_reads_pair",
                columnNames = {"community_id", "user_id"}))
@Getter
@Setter
@NoArgsConstructor
public class CommunityChatRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "community_id", nullable = false)
    private Long communityId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The newest message id the member has seen (0 when none). */
    @Column(name = "last_read_message_id", nullable = false)
    private long lastReadMessageId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
