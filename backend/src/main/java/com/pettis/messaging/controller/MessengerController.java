// Messenger overview, online status and chat uploads.
// Feature: Messages and group chat.
package com.pettis.messaging.controller;

import com.pettis.auth.model.User;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.messaging.dto.ChatDtos.*;
import com.pettis.messaging.dto.MessagingDtos.ConversationView;
import com.pettis.messaging.service.ChatMediaService;
import com.pettis.messaging.service.CommunityChatService;
import com.pettis.messaging.service.MessagingService;
import com.pettis.messaging.service.PresenceService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Messenger helpers: the sidebar overview (conversations, rooms and every badge in one call), chat photo and video
 * uploads, presence lookups and the polling-fallback heartbeat used when the WebSocket cannot connect.
 */
@RestController
@RequestMapping("/api")
public class MessengerController {

    static final int MAX_PRESENCE_IDS = 100;

    private final MessagingService messaging;
    private final CommunityChatService rooms;
    private final CommunityMemberRepository members;
    private final NotificationCenter notifications;
    private final PresenceService presence;
    private final ChatMediaService media;

    public MessengerController(MessagingService messaging, CommunityChatService rooms,
                               CommunityMemberRepository members, NotificationCenter notifications,
                               PresenceService presence, ChatMediaService media) {
        this.messaging = messaging;
        this.rooms = rooms;
        this.members = members;
        this.notifications = notifications;
        this.presence = presence;
        this.media = media;
    }

    @GetMapping("/messenger/overview")
    public MessengerOverview overview(@AuthenticationPrincipal User user) {
        List<ConversationView> conversations = messaging.listConversations(user);
        List<RoomSummary> list = rooms.rooms(user, members.findForUser(user.getId()));
        long directUnread = conversations.stream().filter(c -> !c.blockedByMe()).mapToLong(ConversationView::unreadCount).sum();
        long roomUnread = list.stream().mapToLong(RoomSummary::unreadCount).sum();
        return new MessengerOverview(conversations, list, directUnread, roomUnread,
                notifications.unreadCount(user).count());
    }

    /**
     * Uploads one photo (JPG, PNG, WEBP up to 8 MB) or video (MP4, WEBM up to 25 MB) for a chat message. Send the
     * raw file as the body with its own Content-Type (?filename= optional), or multipart field "file" (photos only,
     * the server's multipart limit is 8 MB). Returns {type, url, publicId, contentType, size}.
     */
    @PostMapping("/messenger/media")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMediaUpload upload(@AuthenticationPrincipal User user,
                                  @RequestParam(value = "file", required = false) MultipartFile file,
                                  @RequestParam(required = false) String filename,
                                  HttpServletRequest request) throws IOException {
        if (file != null) {
            try (InputStream in = file.getInputStream()) {
                return media.upload(user.getId(), file.getContentType(), file.getOriginalFilename(), file.getSize(), in);
            }
        }
        try (InputStream in = request.getInputStream()) {
            return media.upload(user.getId(), request.getContentType(), filename, request.getContentLengthLong(), in);
        }
    }

    /** ?userIds=1,2,3 (at most 100): online flag and last-seen time. */
    @GetMapping("/presence")
    public List<PresenceView> presence(@AuthenticationPrincipal User user,
                                       @RequestParam(required = false) String userIds) {
        List<Long> ids;
        try {
            ids = userIds == null || userIds.isBlank() ? List.copyOf(messaging.partnerIds(user))
                    : Arrays.stream(userIds.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                            .map(Long::valueOf).distinct().toList();
        } catch (NumberFormatException e) {
            throw new CommunityFieldException("userIds", "Use comma separated user ids");
        }
        if (ids.size() > MAX_PRESENCE_IDS) {
            throw new CommunityFieldException("userIds", "At most " + MAX_PRESENCE_IDS + " users at a time");
        }
        return presence.presenceOf(ids);
    }

    /** Polling fallback: "I am online and have this chat open" (kind dm|room, id). */
    @PostMapping("/presence/heartbeat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void heartbeat(@AuthenticationPrincipal User user, @RequestBody(required = false) ViewingRequest req) {
        presence.pollingHeartbeat(user.getId(), req == null ? null : req.kind(), req == null ? null : req.id());
    }
}
