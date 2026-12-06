package com.pettis.controller;

import com.pettis.dto.MessagingDtos.*;
import com.pettis.model.User;
import com.pettis.service.MessagingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Direct messages between pet owners (Module 2, Mashia). Login required. Not related to /api/assistant.
 * Clients poll (no websockets): GET .../messages?afterId= for new messages, GET /conversations for the list.
 */
@RestController
@RequestMapping("/api/messages")
public class MessagingController {

    private final MessagingService messaging;

    public MessagingController(MessagingService messaging) {
        this.messaging = messaging;
    }

    @GetMapping("/conversations")
    public List<ConversationView> conversations(@AuthenticationPrincipal User user) {
        return messaging.listConversations(user);
    }

    /** Opens the conversation with that user (the existing one if there is one). */
    @PostMapping("/conversations")
    public ConversationView start(@AuthenticationPrincipal User user,
                                  @Valid @RequestBody StartConversationRequest req) {
        return messaging.startConversation(user, req);
    }

    @GetMapping("/conversations/{id}/messages")
    public MessagePage messages(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @RequestParam(required = false) Long afterId,
                                @RequestParam(required = false) Long beforeId,
                                @RequestParam(required = false) Integer size) {
        return messaging.messages(user, id, afterId, beforeId, size);
    }

    @PostMapping("/conversations/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageView send(@AuthenticationPrincipal User user, @PathVariable Long id,
                            @Valid @RequestBody SendMessageRequest req) {
        return messaging.send(user, id, req);
    }

    @PatchMapping("/conversations/{id}/read")
    public ReadResult read(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return messaging.markRead(user, id);
    }

    /** Total unread messages, for the badge on the Messages link. */
    @GetMapping("/unread-count")
    public UnreadCount unread(@AuthenticationPrincipal User user) {
        return messaging.unreadCount(user);
    }

    /** People search by display name only: at least 2 characters, at most 10 results, never the caller. */
    @GetMapping("/users")
    public List<PersonView> users(@AuthenticationPrincipal User user, @RequestParam(required = false) String query) {
        return messaging.searchPeople(user, query);
    }

    @PostMapping("/block/{userId}")
    public BlockStatus block(@AuthenticationPrincipal User user, @PathVariable Long userId) {
        return messaging.block(user, userId);
    }

    @DeleteMapping("/block/{userId}")
    public BlockStatus unblock(@AuthenticationPrincipal User user, @PathVariable Long userId) {
        return messaging.unblock(user, userId);
    }
}
