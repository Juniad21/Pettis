// Pet posts, likes, saves, comments and reports.
// Feature: Pet Posts.
package com.pettis.posts.controller;

import com.pettis.auth.model.User;
import com.pettis.posts.dto.PetPostDtos.*;
import com.pettis.posts.service.InteractionService;
import com.pettis.posts.service.PostMediaService;
import com.pettis.posts.service.PostService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Pet Posts and Interactions (Module 2, Pronoy). Login required (covered by anyRequest().authenticated()).
 * Mapped under /api/pet-posts because /api/posts/{postId} already belongs to the Communities discussions.
 */
@RestController
@RequestMapping("/api/pet-posts")
public class PostController {

    private final PostService posts;
    private final InteractionService interactions;
    private final PostMediaService media;

    public PostController(PostService posts, InteractionService interactions, PostMediaService media) {
        this.posts = posts;
        this.interactions = interactions;
        this.media = media;
    }

    // ---------- posts ----------

    @GetMapping
    public PostPage feed(@AuthenticationPrincipal User user,
                         @RequestParam(required = false) String species,
                         @RequestParam(required = false) String tag,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) Boolean mine,
                         @RequestParam(required = false) Boolean saved,
                         @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size) {
        return posts.feed(user, species, tag, q, Boolean.TRUE.equals(mine), Boolean.TRUE.equals(saved), page, size);
    }

    @GetMapping("/mine")
    public PostPage mine(@AuthenticationPrincipal User user, @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size) {
        return posts.mine(user, page, size);
    }

    @GetMapping("/saved")
    public PostPage saved(@AuthenticationPrincipal User user, @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size) {
        return posts.saved(user, page, size);
    }

    /** JSON with media already uploaded through POST /media (the same two-step flow as pet photos). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PostView create(@AuthenticationPrincipal User user, @Valid @RequestBody CreatePostRequest req) {
        return posts.create(user, req);
    }

    @GetMapping("/{id}")
    public PostView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return posts.get(user, id);
    }

    @PutMapping("/{id}")
    public PostView update(@AuthenticationPrincipal User user, @PathVariable Long id,
                           @Valid @RequestBody UpdatePostRequest req) {
        return posts.update(user, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        posts.delete(user, id);
    }

    /**
     * Uploads one photo or video and returns {type, url, publicId, contentType, size}. Send either multipart
     * (field "file", photos only: the server's multipart limit is 8 MB) or the raw file as the body with its own
     * Content-Type (photos and videos up to 25 MB), optionally with ?filename=.
     */
    @PostMapping("/media")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadedMedia upload(@AuthenticationPrincipal User user,
                                @RequestParam(value = "file", required = false) MultipartFile file,
                                @RequestParam(required = false) String filename,
                                HttpServletRequest request) throws IOException {
        if (file != null) {
            return media.upload(user.getId(), file);
        }
        try (InputStream in = request.getInputStream()) {
            return media.upload(user.getId(), request.getContentType(), filename, request.getContentLengthLong(), in);
        }
    }

    // ---------- likes, saves, reports ----------

    @PostMapping("/{id}/like")
    public LikeResult like(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return interactions.toggleLike(user, id);
    }

    @PostMapping("/{id}/save")
    public SaveResult save(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return interactions.toggleSave(user, id);
    }

    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResult report(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @Valid @RequestBody ReportRequest req) {
        return interactions.report(user, id, req);
    }

    // ---------- comments ----------

    @GetMapping("/{id}/comments")
    public CommentPage comments(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @RequestParam(required = false) Integer page,
                                @RequestParam(required = false) Integer size) {
        return interactions.listComments(user, id, page, size);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentView addComment(@AuthenticationPrincipal User user, @PathVariable Long id,
                                  @Valid @RequestBody CommentRequest req) {
        return interactions.addComment(user, id, req);
    }

    @PutMapping("/comments/{commentId}")
    public CommentView editComment(@AuthenticationPrincipal User user, @PathVariable Long commentId,
                                   @Valid @RequestBody CommentRequest req) {
        return interactions.editComment(user, commentId, req);
    }

    /** Soft delete; returns the comment as it now shows ("[removed]"). */
    @DeleteMapping("/comments/{commentId}")
    public CommentView deleteComment(@AuthenticationPrincipal User user, @PathVariable Long commentId) {
        return interactions.deleteComment(user, commentId);
    }
}
