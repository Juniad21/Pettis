// Shapes for communities, threads and replies.
// Feature: Communities.
package com.pettis.communities.dto;

import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityTopic;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Communities and group discussions (Module 2, Mashia). PRIVACY: a user is only ever shown as UserRef (id and
 * display name). No DTO here has an email, phone or password field.
 */
public final class CommunityDtos {
    private CommunityDtos() {}

    /** A user as everyone else sees them: id and display name (the account's full name), nothing else. */
    public record UserRef(Long id, String displayName) {}

    // ---------- communities ----------

    public record CreateCommunityRequest(
            @NotBlank(message = "Name is required")
                    @Size(min = 3, max = 60, message = "Name must be between 3 and 60 characters") String name,
            @NotNull(message = "Topic is required") CommunityTopic topic,
            @Size(max = 500, message = "Description must be at most 500 characters") String description) {}

    /**
     * One card on the communities page. memberCount and threadCount are counted, never stored. myRole is null when
     * the viewer is not a member.
     */
    public record CommunitySummary(
            Long id, String name, String slug, String description, CommunityTopic topic, long memberCount,
            long threadCount, boolean joined, CommunityRole myRole, Instant createdAt) {}

    public record CommunityPage(List<CommunitySummary> items, int page, int size, long totalElements,
                                int totalPages) {}

    /** GET /api/communities/{id}. createdBy is null if that account was deleted. */
    public record CommunityDetail(
            Long id, String name, String slug, String description, CommunityTopic topic, long memberCount,
            long threadCount, UserRef createdBy, Instant createdAt, boolean joined, CommunityRole myRole,
            boolean canPost, boolean canModerate, boolean owner) {}

    public record MemberView(UserRef user, CommunityRole role, Instant joinedAt, boolean me) {}

    /** Body of PATCH /api/communities/{id}/members/{userId}/role. OWNER transfers ownership to that member. */
    public record RoleChangeRequest(@NotNull(message = "Role is required") CommunityRole role) {}

    // ---------- discussions ----------

    public record CreateThreadRequest(
            @NotBlank(message = "Title is required")
                    @Size(min = 3, max = 120, message = "Title must be between 3 and 120 characters") String title,
            @NotBlank(message = "Write something to start the discussion")
                    @Size(max = 3000, message = "Text must be at most 3000 characters") String body) {}

    /** One row of the thread list. excerpt is the start of the opening post. replyCount skips removed replies. */
    public record ThreadSummary(
            Long id, Long communityId, String title, String excerpt, UserRef author, boolean pinned, boolean locked,
            long replyCount, Instant createdAt, Instant lastActivityAt) {}

    public record ThreadPage(List<ThreadSummary> items, int page, int size, long totalElements, int totalPages) {}

    public record CommunityRef(Long id, String name, String slug, CommunityTopic topic) {}

    /** A reply. A removed reply has deleted = true, body "[removed]" and no author. */
    public record PostView(
            Long id, Long threadId, UserRef author, String body, Instant createdAt, Instant editedAt,
            boolean deleted, boolean mine, boolean canEdit, boolean canDelete) {}

    public record PostPage(List<PostView> items, int page, int size, long totalElements, int totalPages) {}

    /** GET /api/threads/{id}: the opening post, the viewer's permissions and one page of replies (oldest first). */
    public record ThreadDetail(
            Long id, CommunityRef community, String title, String body, UserRef author, boolean pinned,
            boolean locked, long replyCount, Instant createdAt, Instant lastActivityAt, CommunityRole myRole,
            boolean canReply, boolean canModerate, PostPage replies) {}

    /** Body of POST /api/threads/{id}/posts and PUT /api/posts/{id}. */
    public record PostRequest(
            @NotBlank(message = "Reply cannot be empty")
                    @Size(max = 2000, message = "Reply must be at most 2000 characters") String body) {}

    public record PinRequest(@NotNull(message = "pinned is required") Boolean pinned) {}

    public record LockRequest(@NotNull(message = "locked is required") Boolean locked) {}
}
