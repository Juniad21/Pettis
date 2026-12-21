// Live group chat of a community.
// Feature: Messages and group chat.
package com.pettis.messaging.controller;

import com.pettis.auth.model.User;
import com.pettis.messaging.dto.ChatDtos.*;
import com.pettis.messaging.dto.MessagingDtos.ReactionRequest;
import com.pettis.messaging.dto.MessagingDtos.SendMessageRequest;
import com.pettis.messaging.service.CommunityChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Live group chat of a community (members only). Messages are sent here and broadcast after saving on
 * /topic/community.{id}. Errors use the {message, fieldErrors} format (MessengerExceptionHandler).
 */
@RestController
@RequestMapping("/api/communities/{id}/chat")
public class CommunityChatController {

    private final CommunityChatService chat;

    public CommunityChatController(CommunityChatService chat) {
        this.chat = chat;
    }

    @GetMapping("/messages")
    public RoomMessagePage messages(@AuthenticationPrincipal User user, @PathVariable Long id,
                                    @RequestParam(required = false) Long afterId,
                                    @RequestParam(required = false) Long beforeId,
                                    @RequestParam(required = false) Integer size) {
        return chat.messages(user, id, afterId, beforeId, size);
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomMessageView send(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @Valid @RequestBody SendMessageRequest req) {
        return chat.send(user, id, req);
    }

    /** Unsend your own message; it stays as "This message was removed". */
    @DeleteMapping("/messages/{messageId}")
    public RoomMessageView unsend(@AuthenticationPrincipal User user, @PathVariable Long id,
                                  @PathVariable Long messageId) {
        return chat.unsend(user, id, messageId);
    }

    @PutMapping("/messages/{messageId}/reaction")
    public RoomMessageView react(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @PathVariable Long messageId, @Valid @RequestBody ReactionRequest req) {
        return chat.react(user, id, messageId, req);
    }

    @PatchMapping("/read")
    public ReadResult read(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return chat.markRead(user, id);
    }

    /** Members with role and live online state (green dots), online first. Display names only. */
    @GetMapping("/members")
    public List<OnlineMemberView> members(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return chat.onlineMembers(user, id);
    }
}
