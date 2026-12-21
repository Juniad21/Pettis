// Shapes for direct messages.
// Feature: Messages and group chat.
package com.pettis.messaging.dto;

import com.pettis.communities.dto.CommunityDtos.UserRef;
import com.pettis.messaging.model.ChatMessageType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Direct messages between pet owners (Module 2, Mashia). PRIVACY: users are only UserRef (id and display name).
 * Nothing here tells a user that someone blocked them; blockedByMe is only ever about the viewer's own blocks.
 */
public final class MessagingDtos {
    private MessagingDtos() {}

    public record StartConversationRequest(@NotNull(message = "Choose who to message") Long userId) {}

    /**
     * One row of the conversation list. lastMessage is a short preview (null before the first message);
     * unreadCount counts messages from the other person not read yet.
     */
    public record ConversationView(
            Long id, UserRef otherUser, String lastMessage, boolean lastMessageMine, Instant lastMessageAt,
            long unreadCount, boolean blockedByMe, Instant createdAt) {}

    /**
     * One direct message. messageType is TEXT, STICKER, IMAGE or VIDEO (old rows: TEXT). A removed (unsent) message
     * has deleted = true, an empty body and no sticker or media. replyTo is a short quote of the answered message.
     * reactions are grouped by emoji. deliveredAt and readAt drive the "Delivered" and "Seen" receipts.
     */
    public record MessageView(
            Long id, Long conversationId, UserRef sender, boolean mine, String body, Instant createdAt,
            Instant readAt, ChatMessageType messageType, String stickerKey, String mediaUrl, Integer mediaWidth,
            Integer mediaHeight, ReplyPreview replyTo, boolean deleted, Instant editedAt, Instant deliveredAt,
            List<ReactionSummary> reactions) {

        /** A plain text message (the original shape). */
        public MessageView(Long id, Long conversationId, UserRef sender, boolean mine, String body, Instant createdAt,
                           Instant readAt) {
            this(id, conversationId, sender, mine, body, createdAt, readAt, ChatMessageType.TEXT, null, null, null,
                    null, null, false, null, null, List.of());
        }
    }

    /** A quoted message under a reply. preview is a short text ("Photo", "Sticker", or the first words). */
    public record ReplyPreview(Long id, UserRef sender, ChatMessageType messageType, String preview, boolean deleted) {}

    /**
     * One emoji under a message: how many people chose it, whether the viewer did, and their user ids (group chat
     * pushes are the same for every member, so the browser works out "mine" from userIds).
     */
    public record ReactionSummary(String emoji, long count, boolean mine, List<Long> userIds) {}

    /** Body of PUT .../reaction. The same emoji again removes the viewer's reaction. */
    public record ReactionRequest(
            @NotBlank(message = "Choose a reaction") @Size(max = 16, message = "Unknown reaction") String emoji) {}

    /** Messages oldest first. hasOlder is true when "load older" would return more (false when polling). */
    public record MessagePage(List<MessageView> items, boolean hasOlder) {}

    /**
     * Body of POST .../messages (direct and community chat). Only body is needed for text (the original shape).
     * STICKER needs stickerKey; IMAGE and VIDEO need mediaUrl from POST /api/messenger/media (body is an optional
     * caption). replyToMessageId must be a message of the same chat.
     */
    public record SendMessageRequest(
            @Size(max = 1000, message = "Message must be at most 1000 characters") String body,
            ChatMessageType messageType,
            @Size(max = 60) @Pattern(regexp = "[a-z0-9-]{1,30}/[a-z0-9-]{1,28}", message = "Unknown sticker")
                    String stickerKey,
            @Size(max = 600, message = "Media link is too long") String mediaUrl,
            @Size(max = 255) String mediaPublicId,
            @Min(value = 1, message = "Media width must be positive") @Max(value = 20000) Integer mediaWidth,
            @Min(value = 1, message = "Media height must be positive") @Max(value = 20000) Integer mediaHeight,
            Long replyToMessageId) {

        /** A plain text message. */
        public SendMessageRequest(String body) {
            this(body, null, null, null, null, null, null, null);
        }

        public ChatMessageType typeOrText() {
            return ChatMessageType.orText(messageType);
        }

        /** Text needs words, a sticker its key and a photo or video its link (checked again in the service). */
        @AssertTrue(message = "Message cannot be empty")
        public boolean isContentPresent() {
            return switch (typeOrText()) {
                case TEXT -> body != null && !body.isBlank();
                case STICKER -> stickerKey != null && !stickerKey.isBlank();
                case IMAGE, VIDEO -> mediaUrl != null && !mediaUrl.isBlank();
            };
        }
    }

    public record ReadResult(int markedRead) {}

    public record UnreadCount(long count) {}

    /** A people-search result: display name only. */
    public record PersonView(Long id, String displayName, boolean blockedByMe) {}

    public record BlockStatus(Long userId, boolean blocked) {}
}
