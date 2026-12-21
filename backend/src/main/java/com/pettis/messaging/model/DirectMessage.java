// One direct message.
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

    // ---------- messenger upgrade (all nullable, so existing rows keep working: null type = TEXT) ----------

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", length = 10)
    private ChatMessageType messageType;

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

    /** Plain column (no foreign key): the message this one answers, in the same conversation. */
    @Column(name = "reply_to_message_id")
    private Long replyToMessageId;

    /** Set when the recipient was online at send time or connected later ("Delivered"). */
    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "edited_at")
    private Instant editedAt;

    /** Unsend: the content is cleared and the row shows "This message was removed". */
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
