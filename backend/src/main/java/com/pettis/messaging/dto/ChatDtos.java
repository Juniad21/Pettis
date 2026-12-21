// Shapes for group chat, online status and uploads.
// Feature: Messages and group chat.
package com.pettis.messaging.dto;

import com.pettis.communities.dto.CommunityDtos.UserRef;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.messaging.dto.MessagingDtos.ConversationView;
import com.pettis.messaging.dto.MessagingDtos.ReactionSummary;
import com.pettis.messaging.dto.MessagingDtos.ReplyPreview;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.posts.model.PostMediaType;
import java.time.Instant;
import java.util.List;

/**
 * Real-time messenger (community group chat, presence, chat media, the messenger sidebar). PRIVACY: users are only
 * UserRef (id and display name), exactly like CommunityDtos and MessagingDtos.
 */
public final class ChatDtos {
    private ChatDtos() {}

    /** One group chat message. Same shape as a direct MessageView, with communityId instead of conversationId. */
    public record RoomMessageView(
            Long id, Long communityId, UserRef sender, boolean mine, String body, Instant createdAt,
            ChatMessageType messageType, String stickerKey, String mediaUrl, Integer mediaWidth, Integer mediaHeight,
            ReplyPreview replyTo, boolean deleted, Instant editedAt, List<ReactionSummary> reactions) {}

    /** Messages oldest first. hasOlder is true when "load older" would return more (false when polling). */
    public record RoomMessagePage(List<RoomMessageView> items, boolean hasOlder) {}

    /** A community in the messenger sidebar: the viewer's role, unread count and the last message preview. */
    public record RoomSummary(
            Long communityId, String name, CommunityTopic topic, CommunityRole myRole, long unreadCount,
            String lastMessage, UserRef lastSender, Instant lastMessageAt) {}

    /** GET /api/messenger/overview: everything the sidebar and the badges need in one call. */
    public record MessengerOverview(
            List<ConversationView> conversations, List<RoomSummary> rooms, long directUnread, long roomUnread,
            long notificationsUnread) {}

    /** Online status. lastSeenAt is null for someone who never connected. */
    public record PresenceView(Long userId, boolean online, Instant lastSeenAt) {}

    /** A community member in the live members list (green dot, role badge, "Start chat"). */
    public record OnlineMemberView(UserRef user, CommunityRole role, boolean online, Instant lastSeenAt, boolean me) {}

    /** Result of POST /api/messenger/media: send url (and publicId) back in the message. */
    public record ChatMediaUpload(PostMediaType type, String url, String publicId, String contentType, long size) {}

    /** Body of the polling fallback heartbeat and of the STOMP /app/viewing frame: what the user has open. */
    public record ViewingRequest(String kind, Long id) {}

    /** Body of the STOMP /app/typing frame. kind is "dm" or "room". */
    public record TypingRequest(String kind, Long id, Boolean typing) {}

    public record ReadResult(int markedRead) {}

    /**
     * What the server pushes over STOMP: type says what happened ("dm.message", "dm.update", "dm.read",
     * "dm.typing", "room.message", "room.update", "room.typing", "notification", "presence") and data carries it.
     */
    public record RealtimeEvent(String type, Object data) {}

    /** data of a "dm.typing" or "room.typing" event. */
    public record TypingEvent(String kind, Long id, UserRef user, boolean typing) {}

    /** data of a "dm.read" event: the other person has read the conversation up to now. */
    public record ReadEvent(Long conversationId, Long readerId, Instant readAt) {}
}
