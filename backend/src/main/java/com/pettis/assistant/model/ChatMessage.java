// One message of the AI chat.
// Feature: AI Pet Assistant.
package com.pettis.assistant.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * One message of the AI Pet Assistant chat (Stage 5).
 * petId is a plain column with no foreign key, and petName is a snapshot, so deleting a pet never fails
 * because of old chat messages. The user foreign key is ON DELETE CASCADE in the database.
 */
@Entity
@Table(name = "chat_messages", indexes = @Index(name = "idx_chat_messages_user", columnList = "user_id"))
@Getter
@Setter
@NoArgsConstructor
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ChatRole role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** The pet the question was about, if any. Not a foreign key. */
    private Long petId;

    @Column(length = 60)
    private String petName;

    /** True when the reply came from the built-in offline tips instead of Gemini. */
    @Column(nullable = false)
    private boolean fallback = false;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
