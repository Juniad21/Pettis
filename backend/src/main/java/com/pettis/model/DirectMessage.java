package com.pettis.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One message in a direct conversation. readAt is set when the other participant opens the chat. */
@Entity
@Table(name = "direct_messages", indexes = {
        @Index(name = "idx_direct_messages_conversation_id", columnList = "conversation_id, id"),
        @Index(name = "idx_direct_messages_sender_id", columnList = "sender_id")
})
@Getter
@Setter
@NoArgsConstructor
public class DirectMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_direct_messages_conversation"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private DirectConversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false, foreignKey = @ForeignKey(name = "fk_direct_messages_sender"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User sender;

    @Column(nullable = false, length = 1000)
    private String body;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant readAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
