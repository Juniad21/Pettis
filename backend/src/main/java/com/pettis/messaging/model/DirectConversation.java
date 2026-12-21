// A conversation between two people.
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
 * A one-to-one chat between two users. The pair is stored in canonical order (userA has the smaller id), and the
 * unique constraint makes sure one pair has exactly one conversation. Not related to the AI assistant's
 * chat_messages table.
 */
@Entity
@Table(name = "direct_conversations",
        uniqueConstraints = @UniqueConstraint(name = "uq_direct_conversations_pair",
                columnNames = {"user_a_id", "user_b_id"}),
        indexes = @Index(name = "idx_direct_conversations_user_b_id", columnList = "user_b_id"))
@Getter
@Setter
@NoArgsConstructor
public class DirectConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_a_id", nullable = false, foreignKey = @ForeignKey(name = "fk_direct_conversations_user_a"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User userA;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_b_id", nullable = false, foreignKey = @ForeignKey(name = "fk_direct_conversations_user_b"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User userB;

    /**
     * Who opened it. Until the first message is sent, only this user sees the conversation in their list, so the
     * other person is not shown an empty chat. Plain column, no foreign key.
     */
    private Long startedById;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Null until the first message. */
    private Instant lastMessageAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
