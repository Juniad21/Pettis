// Discussion threads and replies.
// Feature: Communities.
package com.pettis.communities.controller;

import com.pettis.auth.model.User;
import com.pettis.communities.dto.CommunityDtos.*;
import com.pettis.communities.service.DiscussionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Group discussions inside communities (Module 2, Mashia). Login required. */
@RestController
@RequestMapping("/api")
public class DiscussionController {

    private final DiscussionService discussions;

    public DiscussionController(DiscussionService discussions) {
        this.discussions = discussions;
    }

    @GetMapping("/communities/{id}/threads")
    public ThreadPage threads(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @RequestParam(required = false) Integer page,
                              @RequestParam(required = false) Integer size) {
        return discussions.listThreads(user, id, page, size);
    }

    @PostMapping("/communities/{id}/threads")
    @ResponseStatus(HttpStatus.CREATED)
    public ThreadSummary createThread(@AuthenticationPrincipal User user, @PathVariable Long id,
                                      @Valid @RequestBody CreateThreadRequest req) {
        return discussions.createThread(user, id, req);
    }

    @GetMapping("/threads/{threadId}")
    public ThreadDetail thread(@AuthenticationPrincipal User user, @PathVariable Long threadId,
                               @RequestParam(required = false) Integer page,
                               @RequestParam(required = false) Integer size) {
        return discussions.getThread(user, threadId, page, size);
    }

    @PostMapping("/threads/{threadId}/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public PostView reply(@AuthenticationPrincipal User user, @PathVariable Long threadId,
                          @Valid @RequestBody PostRequest req) {
        return discussions.reply(user, threadId, req);
    }

    @PutMapping("/posts/{postId}")
    public PostView edit(@AuthenticationPrincipal User user, @PathVariable Long postId,
                         @Valid @RequestBody PostRequest req) {
        return discussions.edit(user, postId, req);
    }

    /** Soft delete; returns the reply as it now shows ("[removed]"). */
    @DeleteMapping("/posts/{postId}")
    public PostView delete(@AuthenticationPrincipal User user, @PathVariable Long postId) {
        return discussions.delete(user, postId);
    }

    @PatchMapping("/threads/{threadId}/pin")
    public ThreadSummary pin(@AuthenticationPrincipal User user, @PathVariable Long threadId,
                             @Valid @RequestBody PinRequest req) {
        return discussions.pin(user, threadId, req);
    }

    @PatchMapping("/threads/{threadId}/lock")
    public ThreadSummary lock(@AuthenticationPrincipal User user, @PathVariable Long threadId,
                              @Valid @RequestBody LockRequest req) {
        return discussions.lock(user, threadId, req);
    }
}
