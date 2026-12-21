// Real-time events: typing, heartbeat and open chat.
// Feature: Messages and group chat.
package com.pettis.messaging.controller;

import com.pettis.auth.model.User;
import com.pettis.common.security.StompPrincipal;
import com.pettis.messaging.dto.ChatDtos.TypingRequest;
import com.pettis.messaging.dto.ChatDtos.ViewingRequest;
import com.pettis.messaging.service.CommunityChatService;
import com.pettis.messaging.service.MessagingService;
import com.pettis.messaging.service.PresenceService;
import java.security.Principal;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * STOMP application messages (/app/...) and session events. Chat messages themselves are sent through the REST API
 * (same validation and limits); these frames only carry what is never stored: typing, which chat is open, and the
 * 30 second presence heartbeat.
 */
@Controller
public class ChatSocketController {

    private final PresenceService presence;
    private final MessagingService messaging;
    private final CommunityChatService rooms;

    public ChatSocketController(PresenceService presence, MessagingService messaging, CommunityChatService rooms) {
        this.presence = presence;
        this.messaging = messaging;
        this.rooms = rooms;
    }

    /** {kind: "dm"|"room", id, typing}. Ignored when the user is not in that chat. */
    @MessageMapping("/typing")
    public void typing(TypingRequest req, Principal principal) {
        if (!(principal instanceof StompPrincipal p) || req == null || req.id() == null) {
            return;
        }
        boolean typing = !Boolean.FALSE.equals(req.typing());
        if (PresenceService.DM.equals(req.kind())) {
            messaging.typing(asUser(p), req.id(), typing);
        } else if (PresenceService.ROOM.equals(req.kind())) {
            rooms.typing(asUser(p), req.id(), typing);
        }
    }

    /** {kind: "dm"|"room"|null, id}: the chat this tab has open (no notification for it while open). */
    @MessageMapping("/viewing")
    public void viewing(ViewingRequest req, @Header("simpSessionId") String sessionId) {
        presence.viewing(sessionId, req == null ? null : req.kind(), req == null ? null : req.id());
    }

    @MessageMapping("/presence.heartbeat")
    public void heartbeat(@Header("simpSessionId") String sessionId) {
        presence.heartbeat(sessionId);
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        if (event.getUser() instanceof StompPrincipal p) {
            String sessionId = (String) event.getMessage().getHeaders().get("simpSessionId");
            presence.connect(sessionId, p.userId());
            try {
                messaging.markDelivered(p.userId());
            } catch (RuntimeException e) {
                // receipts are a nicety: never fail the connection for them
            }
        }
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        presence.disconnect(event.getSessionId());
    }

    /** A transient User carrying only the id and display name (never saved). */
    private static User asUser(StompPrincipal p) {
        User u = new User();
        u.setId(p.userId());
        u.setFullName(p.displayName());
        return u;
    }
}
