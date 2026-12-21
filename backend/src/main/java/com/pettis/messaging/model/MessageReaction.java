// One reaction on a message.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * An emoji reaction to a direct or group chat message: one per user per message (choosing another emoji replaces
 * it, choosing the same one removes it). messageId is a plain column; scope says which table it points at.
 */
@Entity
@Table(name = "message_reactions",
        uniqueConstraints = @UniqueConstraint(name = "uq_message_reactions_one_per_user",
                columnNames = {"scope", "message_id", "user_id"}),
        indexes = @Index(name = "idx_message_reactions_message", columnList = "scope, message_id"))
@Getter
@Setter
@NoArgsConstructor
public class MessageReaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChatScope scope;

    @Column(name = "message_id", nullable = false)
    private Long messageId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_message_reactions_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false, length = 16)
    private String emoji;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
