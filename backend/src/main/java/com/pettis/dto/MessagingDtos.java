package com.pettis.dto;

import com.pettis.dto.CommunityDtos.UserRef;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

    public record MessageView(
            Long id, Long conversationId, UserRef sender, boolean mine, String body, Instant createdAt,
            Instant readAt) {}

    /** Messages oldest first. hasOlder is true when "load older" would return more (false when polling). */
    public record MessagePage(List<MessageView> items, boolean hasOlder) {}

    public record SendMessageRequest(
            @NotBlank(message = "Message cannot be empty")
                    @Size(max = 1000, message = "Message must be at most 1000 characters") String body) {}

    public record ReadResult(int markedRead) {}

    public record UnreadCount(long count) {}

    /** A people-search result: display name only. */
    public record PersonView(Long id, String displayName, boolean blockedByMe) {}

    public record BlockStatus(Long userId, boolean blocked) {}
}
