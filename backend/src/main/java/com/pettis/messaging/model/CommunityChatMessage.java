// One group chat message.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * One message of a community's live group chat (messenger upgrade of Communities). Only members read and write.
 * Unsend is soft: deletedAt is set and the content is cleared, the row stays as "This message was removed".
 * replyToMessageId is a plain column (no foreign key), so removing an old message never breaks a reply.
 */
@Entity
@Table(name = "community_chat_messages", indexes = {
        @Index(name = "idx_community_chat_messages_community_id", columnList = "community_id, id"),
        @Index(name = "idx_community_chat_messages_sender_id", columnList = "sender_id")
})
@Getter
@Setter
@NoArgsConstructor
public class CommunityChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "community_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_community_chat_messages_community"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Community community;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_community_chat_messages_sender"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User sender;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 10)
    private ChatMessageType messageType = ChatMessageType.TEXT;

    /** Text, or an optional caption for a photo or video. Empty for stickers. */
    @Column(nullable = false, length = 1000)
    private String body = "";

    @Column(name = "sticker_key", length = 60)
    private String stickerKey;

    @Column(name = "media_url", length = 600)
    private String mediaUrl;

    @Column(name = "media_public_id", length = 255)
    private String mediaPublicId;

    @Column(name = "media_width")
    private Integer mediaWidth;

    @Column(name = "media_height")
    private Integer mediaHeight;

    @Column(name = "reply_to_message_id")
    private Long replyToMessageId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "edited_at")
    private Instant editedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
