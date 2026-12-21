// Create, join and manage communities.
// Feature: Communities.
package com.pettis.communities.controller;

import com.pettis.auth.model.User;
import com.pettis.communities.dto.CommunityDtos.*;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.communities.service.CommunityService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Pet communities (Module 2, Mashia). Login required (anyRequest().authenticated()). Errors use the shared
 * {message, fieldErrors} format (see CommunityExceptionHandler).
 */
@RestController
@RequestMapping("/api/communities")
public class CommunityController {

    private final CommunityService communities;

    public CommunityController(CommunityService communities) {
        this.communities = communities;
    }

    /** q searches name and description; mine=true lists only the caller's communities. All optional. */
    @GetMapping
    public CommunityPage list(@AuthenticationPrincipal User user,
                              @RequestParam(required = false) String q,
                              @RequestParam(required = false) CommunityTopic topic,
                              @RequestParam(defaultValue = "false") boolean mine,
                              @RequestParam(required = false) Integer page,
                              @RequestParam(required = false) Integer size) {
        return communities.list(user, q, topic, mine, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommunityDetail create(@AuthenticationPrincipal User user, @Valid @RequestBody CreateCommunityRequest req) {
        return communities.create(user, req);
    }

    @GetMapping("/{id}")
    public CommunityDetail get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return communities.get(user, id);
    }

    @PostMapping("/{id}/join")
    public CommunityDetail join(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return communities.join(user, id);
    }

    /** The OWNER passes transferTo (a member's user id) to hand over ownership while leaving. */
    @DeleteMapping("/{id}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal User user, @PathVariable Long id,
                      @RequestParam(required = false) Long transferTo) {
        communities.leave(user, id, transferTo);
    }

    @GetMapping("/{id}/members")
    public List<MemberView> members(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return communities.members(user, id);
    }

    /** OWNER only. Returns the updated member list. */
    @PatchMapping("/{id}/members/{userId}/role")
    public List<MemberView> changeRole(@AuthenticationPrincipal User user, @PathVariable Long id,
                                       @PathVariable Long userId, @Valid @RequestBody RoleChangeRequest req) {
        return communities.changeRole(user, id, userId, req);
    }

    /** OWNER only; confirm=true is needed while other members are still in it. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id,
                       @RequestParam(defaultValue = "false") boolean confirm) {
        communities.delete(user, id, confirm);
    }
}
