// Checks the login token and chat membership on real-time connections.
// Feature: Shared code.
package com.pettis.common.security;

import com.pettis.auth.repository.UserRepository;
import com.pettis.communities.repository.CommunityMemberRepository;
import java.security.Principal;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * Security for the STOMP endpoint /ws (the HTTP handshake itself is open; see SecurityConfig).
 * <ul>
 *   <li>CONNECT must carry "Authorization: Bearer &lt;jwt&gt;", the same token as the REST API; otherwise the
 *       connection is refused with an ERROR frame.</li>
 *   <li>SUBSCRIBE and SEND need an authenticated session.</li>
 *   <li>Subscriptions are limited to the user's own queues (/user/queue/messages, /user/queue/notifications,
 *       /user/queue/errors), /topic/presence and /topic/community.{id} for communities the user is a member of.</li>
 * </ul>
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    public static final String AUTH_REQUIRED = "Authentication required";
    public static final String NOT_ALLOWED = "Subscription not allowed";
    private static final Pattern ROOM = Pattern.compile("/topic/community\\.(\\d{1,18})");
    private static final Set<String> OPEN = Set.of("/user/queue/messages", "/user/queue/notifications",
            "/user/queue/errors", "/topic/presence");

    private final JwtService jwt;
    private final UserRepository users;
    private final CommunityMemberRepository members;

    public StompAuthInterceptor(JwtService jwt, UserRepository users, CommunityMemberRepository members) {
        this.jwt = jwt;
        this.users = users;
        this.members = members;
    }

    // ===== IMPORTANT: security check for every real-time message =====
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        StompCommand cmd = acc == null ? null : acc.getCommand();
        if (acc == null || cmd == null) {
            return message; // heartbeats and other frames without a command
        }
        switch (cmd) {
            case CONNECT, STOMP -> acc.setUser(authenticate(acc.getFirstNativeHeader("Authorization")));
            case SUBSCRIBE -> checkSubscription(requireUser(acc), acc.getDestination());
            case SEND -> requireUser(acc);
            default -> {
                // DISCONNECT, UNSUBSCRIBE, ACK...: nothing to check
            }
        }
        return message;
    }

    /** The principal for a valid "Bearer" token of an existing account, or an exception (connection refused). */
    StompPrincipal authenticate(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException(AUTH_REQUIRED);
        }
        return jwt.validateAndGetEmail(header.substring(7).trim())
                .flatMap(users::findByEmail)
                .map(u -> new StompPrincipal(u.getId(), u.getFullName()))
                .orElseThrow(() -> new MessageDeliveryException(AUTH_REQUIRED));
    }

    private static StompPrincipal requireUser(StompHeaderAccessor acc) {
        Principal p = acc.getUser();
        if (p instanceof StompPrincipal sp) {
            return sp;
        }
        throw new MessageDeliveryException(AUTH_REQUIRED);
    }

    void checkSubscription(StompPrincipal user, String destination) {
        if (destination == null) {
            throw new MessageDeliveryException(NOT_ALLOWED);
        }
        if (OPEN.contains(destination)) {
            return;
        }
        Matcher m = ROOM.matcher(destination);
        if (m.matches() && members.findMembership(Long.parseLong(m.group(1)), user.userId()).isPresent()) {
            return;
        }
        throw new MessageDeliveryException(NOT_ALLOWED);
    }
}
