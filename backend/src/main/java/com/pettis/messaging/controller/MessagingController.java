// Direct messages between two people.
// Feature: Messages and group chat.
package com.pettis.messaging.controller;

import com.pettis.auth.model.User;
import com.pettis.messaging.dto.MessagingDtos.*;
import com.pettis.messaging.service.MessagingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Direct messages between pet owners (Module 2, Mashia). Login required. Not related to /api/assistant.
 * New messages are pushed live over STOMP (/user/queue/messages) after they are saved; GET .../messages?afterId=
 * stays as the polling fallback when the WebSocket cannot connect.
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

    /** Unsend your own message: the content is cleared and it shows as "This message was removed". */
    @DeleteMapping("/messages/{messageId}")
    public MessageView unsend(@AuthenticationPrincipal User user, @PathVariable Long messageId) {
        return messaging.unsend(user, messageId);
    }

    /** One reaction per person: another emoji replaces it, the same emoji removes it. */
    @PutMapping("/messages/{messageId}/reaction")
    public MessageView react(@AuthenticationPrincipal User user, @PathVariable Long messageId,
                             @Valid @RequestBody ReactionRequest req) {
        return messaging.react(user, messageId, req);
    }
}
