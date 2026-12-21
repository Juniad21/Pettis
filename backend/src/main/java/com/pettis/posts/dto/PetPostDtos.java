// Shapes for posts and comments.
// Feature: Pet Posts.
package com.pettis.posts.dto;

import com.pettis.posts.model.PostMediaType;
import com.pettis.posts.model.PostReportReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Pet Posts and Interactions (Module 2, Pronoy). PRIVACY: a user is only ever shown as AuthorRef (id and display
 * name). No DTO here has an email, phone, password or ntfy field.
 */
public final class PetPostDtos {
    private PetPostDtos() {}

    /** A user as everyone else sees them: id and display name (the account's full name), nothing else. */
    public record AuthorRef(Long id, String displayName) {}

    // ---------- media ----------

    /** Result of POST /api/pet-posts/media. Send it back inside CreatePostRequest.media. */
    public record UploadedMedia(PostMediaType type, String url, String publicId, String contentType, long size) {}

    /**
     * One media item in a create or update request. id is set only for media the post already has (update);
     * new items carry the url and publicId returned by the upload endpoint.
     */
    public record MediaInput(
            Long id,
            @NotNull(message = "Media type is required") PostMediaType type,
            @NotBlank(message = "Media URL is required")
                    @Size(max = 600, message = "Media URL must be at most 600 characters") String url,
            @Size(max = 255, message = "Media id must be at most 255 characters") String publicId) {}

    public record MediaView(Long id, PostMediaType type, String url, int position) {}

    // ---------- posts ----------

    /**
     * petId is optional and must be one of the author's own pets; its name and species are then copied. Without a
     * pet, petName and species are free text. A post with no media needs a caption of at least 10 characters.
     */
    public record CreatePostRequest(
            @NotBlank(message = "Caption is required")
                    @Size(max = 2000, message = "Caption must be at most 2000 characters") String caption,
            Long petId,
            @Size(max = 60, message = "Pet name must be at most 60 characters") String petName,
            @Size(max = 40, message = "Species must be at most 40 characters") String species,
            @Size(max = 5, message = "Use at most 5 tags") List<String> tags,
            @Size(max = 6, message = "A post can have at most 6 photos or videos") List<@Valid MediaInput> media) {}

    /** Caption and tags are replaced; media is replaced only when the list is sent (null keeps the current media). */
    public record UpdatePostRequest(
            @NotBlank(message = "Caption is required")
                    @Size(max = 2000, message = "Caption must be at most 2000 characters") String caption,
            @Size(max = 5, message = "Use at most 5 tags") List<String> tags,
            @Size(max = 6, message = "A post can have at most 6 photos or videos") List<@Valid MediaInput> media) {}

    /**
     * One post. likeCount and commentCount are counted, never stored. hiddenUnderReview is only ever true for the
     * author (nobody else can see a hidden post).
     */
    public record PostView(
            Long id, AuthorRef author, String caption, Long petId, String petName, String species, List<String> tags,
            List<MediaView> media, long likeCount, long commentCount, boolean likedByMe, boolean savedByMe,
            boolean reportedByMe, boolean canEdit, boolean hiddenUnderReview, Instant createdAt, Instant updatedAt) {}

    public record PostPage(List<PostView> items, int page, int size, long totalElements, int totalPages) {}

    public record LikeResult(Long postId, boolean liked, long likeCount) {}

    public record SaveResult(Long postId, boolean saved) {}

    // ---------- comments ----------

    public record CommentRequest(
            @NotBlank(message = "Write a comment first")
                    @Size(max = 500, message = "Comment must be at most 500 characters") String body) {}

    /** A comment. A removed comment has deleted = true, body "[removed]" and no author. */
    public record CommentView(
            Long id, Long postId, AuthorRef author, String body, Instant createdAt, Instant editedAt, boolean deleted,
            boolean mine, boolean canEdit, boolean canDelete) {}

    public record CommentPage(List<CommentView> items, int page, int size, long totalElements, int totalPages) {}

    // ---------- reports ----------

    public record ReportRequest(
            @NotNull(message = "Choose a reason") PostReportReason reason,
            @Size(max = 300, message = "Note must be at most 300 characters") String note) {}

    public record ReportResult(Long postId, boolean reported, String message) {}
}
