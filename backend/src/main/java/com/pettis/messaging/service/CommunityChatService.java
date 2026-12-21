// Group chat; only members can read or write.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.DirectMessageRateLimiter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.communities.service.CommunityService;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.messaging.dto.ChatDtos.*;
import com.pettis.messaging.dto.MessagingDtos.ReactionRequest;
import com.pettis.messaging.dto.MessagingDtos.ReactionSummary;
import com.pettis.messaging.dto.MessagingDtos.ReplyPreview;
import com.pettis.messaging.dto.MessagingDtos.SendMessageRequest;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.model.ChatScope;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.repository.CommunityChatMessageRepository;
import com.pettis.messaging.repository.MessageReactionRepository;
import static com.pettis.communities.service.CommunitySupport.userRef;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Live group chat of a community (the "Chat" tab). Unlike discussions, the chat is for members only: reading,
 * sending, reacting and the online list all answer 403 to non-members and 404 for an unknown community.
 * Sending shares the 30 messages per minute limit with direct messages (DirectMessageRateLimiter). Messages are saved
 * first and broadcast after commit on /topic/community.{id}; see ChatRealtime for the notification rules.
 */
@Service
public class CommunityChatService {

    public static final String MEMBERS_ONLY = "Join this community to use its group chat";
    public static final String MESSAGE_NOT_FOUND = "Message not found";
    public static final int PREVIEW_LENGTH = 80;

    private final CommunityService communities;
    private final CommunityMemberRepository members;
    private final CommunityChatMessageRepository messages;
    private final ChatReadMarkers markers;
    private final MessageReactionRepository reactions;
    private final DirectMessageRateLimiter limiter;
    private final ChatMediaService media;
    private final ChatRealtime realtime;
    private final Supplier<Instant> clock;

    @Autowired
    public CommunityChatService(CommunityService communities, CommunityMemberRepository members,
                                CommunityChatMessageRepository messages, ChatReadMarkers markers,
                                MessageReactionRepository reactions, DirectMessageRateLimiter limiter,
                                ChatMediaService media, ChatRealtime realtime) {
        this(communities, members, messages, markers, reactions, limiter, media, realtime, Instant::now);
    }

    /** For tests. */
    public CommunityChatService(CommunityService communities, CommunityMemberRepository members,
                                CommunityChatMessageRepository messages, ChatReadMarkers markers,
                                MessageReactionRepository reactions, DirectMessageRateLimiter limiter,
                                ChatMediaService media, ChatRealtime realtime, Supplier<Instant> clock) {
        this.communities = communities;
        this.members = members;
        this.messages = messages;
        this.markers = markers;
        this.reactions = reactions;
        this.limiter = limiter;
        this.media = media;
        this.realtime = realtime;
        this.clock = clock;
    }

    // ---------- reading ----------

    /** Oldest first. afterId: only newer (polling). beforeId: the page before ("load older"). size 1-100. */
    @Transactional(readOnly = true)
    public RoomMessagePage messages(User me, Long communityId, Long afterId, Long beforeId, Integer size) {
        Community c = requireMember(me, communityId).getCommunity();
        int n = size == null ? MessagingService.DEFAULT_MESSAGES : size;
        if (n < 1 || n > MessagingService.MAX_MESSAGES) {
            throw new CommunityFieldException("size", "Size must be between 1 and " + MessagingService.MAX_MESSAGES);
        }
        if (afterId != null) {
            return new RoomMessagePage(toViews(messages.findAfter(c.getId(), afterId, PageRequest.of(0, n)), me), false);
        }
        List<CommunityChatMessage> page = beforeId != null
                ? messages.findBefore(c.getId(), beforeId, PageRequest.of(0, n + 1))
                : messages.findLatest(c.getId(), PageRequest.of(0, n + 1));
        boolean hasOlder = page.size() > n;
        List<CommunityChatMessage> shown = new ArrayList<>(page.subList(0, Math.min(n, page.size())));
        Collections.reverse(shown);
        return new RoomMessagePage(toViews(shown, me), hasOlder);
    }

    /** Members with their role and live online state, online first, then by role. Display names only. */
    @Transactional(readOnly = true)
    public List<OnlineMemberView> onlineMembers(User me, Long communityId) {
        communities.require(communityId);
        List<CommunityMember> list = members.findMembers(communityId);
        Map<Long, PresenceView> presence = realtime.presence()
                .presenceOf(list.stream().map(m -> m.getUser().getId()).toList()).stream()
                .collect(Collectors.toMap(PresenceView::userId, Function.identity(), (x, y) -> x));
        return list.stream()
                .map(m -> {
                    PresenceView p = presence.get(m.getUser().getId());
                    return new OnlineMemberView(userRef(m.getUser()), m.getRole(), p != null && p.online(),
                            p == null ? null : p.lastSeenAt(), m.getUser().getId().equals(me.getId()));
                })
                .sorted((a, b) -> Boolean.compare(b.online(), a.online()))
                .toList();
    }

    // ---------- writing ----------

    @Transactional
    public RoomMessageView send(User me, Long communityId, SendMessageRequest req) {
        Community c = requireMember(me, communityId).getCommunity();
        ChatSupport.Content content = ChatSupport.validate(req, media);
        Long replyTo = req.replyToMessageId();
        if (replyTo != null) {
            CommunityChatMessage quoted = messages.findDetail(replyTo).orElse(null);
            if (quoted == null || !quoted.getCommunity().getId().equals(c.getId())) {
                throw new CommunityFieldException("replyToMessageId", "You can only reply to a message in this chat");
            }
        }
        limiter.check(me.getId()); // last, so a refused message never uses up the quota

        CommunityChatMessage m = new CommunityChatMessage();
        m.setCommunity(c);
        m.setSender(me);
        m.setMessageType(content.type());
        m.setBody(content.body());
        m.setStickerKey(content.stickerKey());
        m.setMediaUrl(content.mediaUrl());
        m.setMediaPublicId(content.mediaPublicId());
        m.setMediaWidth(content.mediaWidth());
        m.setMediaHeight(content.mediaHeight());
        m.setReplyToMessageId(replyTo);
        m.setCreatedAt(clock.get());
        CommunityChatMessage saved = messages.saveAndFlush(m);
        markers.advance(c.getId(), me.getId(), saved.getId()); // your own message is read
        RoomMessageView view = toViews(List.of(saved), me).get(0);
        realtime.roomMessage(c, saved, broadcastView(view),
                ChatSupport.preview(saved.getMessageType(), saved.getBody(), false, PREVIEW_LENGTH));
        return view;
    }

    /** Unsend your own message (members only). The content is cleared for everyone. */
    @Transactional
    public RoomMessageView unsend(User me, Long communityId, Long messageId) {
        CommunityChatMessage m = requireMessage(me, communityId, messageId);
        if (!m.getSender().getId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only remove your own messages");
        }
        if (!m.isDeleted()) {
            m.setDeletedAt(clock.get());
            m.setBody("");
            m.setStickerKey(null);
            m.setMediaUrl(null);
            m.setMediaPublicId(null);
            m.setMediaWidth(null);
            m.setMediaHeight(null);
            messages.saveAndFlush(m);
        }
        return pushUpdate(m, me);
    }

    /** One reaction per member and message: same emoji removes it, another emoji replaces it. */
    @Transactional
    public RoomMessageView react(User me, Long communityId, Long messageId, ReactionRequest req) {
        String emoji = ChatSupport.requireReaction(req.emoji());
        CommunityChatMessage m = requireMessage(me, communityId, messageId);
        if (m.isDeleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "This message was removed");
        }
        MessagingService.toggleReaction(reactions, ChatScope.COMMUNITY, m.getId(), me, emoji, clock.get());
        return pushUpdate(m, me);
    }

    /** Marks the room read up to its newest message; clears the room's grouped notification. */
    @Transactional
    public ReadResult markRead(User me, Long communityId) {
        Community c = requireMember(me, communityId).getCommunity();
        int moved = markers.markAllRead(c.getId(), me.getId());
        realtime.roomRead(c.getId(), me.getId());
        return new ReadResult(moved);
    }

    /** Typing indicator (STOMP only, never stored). Ignored for non-members. */
    @Transactional(readOnly = true)
    public void typing(User me, Long communityId, boolean typing) {
        if (members.findMembership(communityId, me.getId()).isPresent()) {
            realtime.roomTyping(communityId, me, typing);
        }
    }

    // ---------- sidebar ----------

    /** The caller's communities with unread counts and the last message (newest activity first). */
    @Transactional(readOnly = true)
    public List<RoomSummary> rooms(User me, Collection<CommunityMember> memberships) {
        if (memberships.isEmpty()) {
            return List.of();
        }
        List<Long> ids = memberships.stream().map(m -> m.getCommunity().getId()).toList();
        Map<Long, Long> unread = CommunitySupport.countMap(messages.countUnread(me.getId(), ids));
        Map<Long, CommunityChatMessage> last = messages.findLastMessages(ids).stream()
                .collect(Collectors.toMap(m -> m.getCommunity().getId(), Function.identity(), (x, y) -> x));
        return memberships.stream().map(mm -> {
            Community c = mm.getCommunity();
            CommunityChatMessage m = last.get(c.getId());
            return new RoomSummary(c.getId(), c.getName(), c.getTopic(), mm.getRole(), unread.getOrDefault(c.getId(), 0L),
                    m == null ? null : ChatSupport.preview(m.getMessageType(), m.getBody(), m.isDeleted(), PREVIEW_LENGTH),
                    m == null ? null : userRef(m.getSender()), m == null ? null : m.getCreatedAt());
        }).sorted((a, b) -> {
            Instant x = a.lastMessageAt();
            Instant y = b.lastMessageAt();
            if (x == null || y == null) {
                return x == null ? (y == null ? a.name().compareToIgnoreCase(b.name()) : 1) : -1;
            }
            return y.compareTo(x);
        }).toList();
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: access check, only members may read or write the group chat =====
    private CommunityMember requireMember(User me, Long communityId) {
        communities.require(communityId); // 404 first
        return members.findMembership(communityId, me.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, MEMBERS_ONLY));
    }

    private CommunityChatMessage requireMessage(User me, Long communityId, Long messageId) {
        requireMember(me, communityId);
        CommunityChatMessage m = messages.findDetail(messageId).orElse(null);
        if (m == null || !m.getCommunity().getId().equals(communityId)) {
            throw ApiException.notFound(MESSAGE_NOT_FOUND);
        }
        return m;
    }

    private RoomMessageView pushUpdate(CommunityChatMessage m, User me) {
        RoomMessageView view = toViews(List.of(m), me).get(0);
        realtime.roomUpdate(m.getCommunity().getId(), broadcastView(view));
        return view;
    }

    /** The same push goes to every member, so "mine" is left false there; the browser compares sender ids. */
    private static RoomMessageView broadcastView(RoomMessageView v) {
        return new RoomMessageView(v.id(), v.communityId(), v.sender(), false, v.body(), v.createdAt(),
                v.messageType(), v.stickerKey(), v.mediaUrl(), v.mediaWidth(), v.mediaHeight(), v.replyTo(),
                v.deleted(), v.editedAt(), v.reactions().stream()
                        .map(r -> new ReactionSummary(r.emoji(), r.count(), false, r.userIds())).toList());
    }

    private List<RoomMessageView> toViews(List<CommunityChatMessage> list, User me) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(CommunityChatMessage::getId).toList();
        Map<Long, List<ReactionSummary>> reacts = ChatSupport.reactions(reactions, ChatScope.COMMUNITY, ids, me.getId());
        Set<Long> replyIds = new HashSet<>();
        for (CommunityChatMessage m : list) {
            if (m.getReplyToMessageId() != null) {
                replyIds.add(m.getReplyToMessageId());
            }
        }
        Map<Long, CommunityChatMessage> quoted = replyIds.isEmpty() ? Map.of() : messages.findWithSender(replyIds)
                .stream().collect(Collectors.toMap(CommunityChatMessage::getId, Function.identity(), (x, y) -> x));
        return list.stream().map(m -> toView(m, me, reacts.getOrDefault(m.getId(), List.of()),
                m.getReplyToMessageId() == null ? null : quoted.get(m.getReplyToMessageId()))).toList();
    }

    static RoomMessageView toView(CommunityChatMessage m, User me, List<ReactionSummary> reacts,
                                  CommunityChatMessage quoted) {
        boolean deleted = m.isDeleted();
        ReplyPreview reply = quoted == null ? null : new ReplyPreview(quoted.getId(), userRef(quoted.getSender()),
                quoted.getMessageType(),
                ChatSupport.preview(quoted.getMessageType(), quoted.getBody(), quoted.isDeleted(), PREVIEW_LENGTH),
                quoted.isDeleted());
        return new RoomMessageView(m.getId(), m.getCommunity().getId(), userRef(m.getSender()),
                m.getSender().getId().equals(me.getId()), deleted ? "" : m.getBody(), m.getCreatedAt(),
                ChatMessageType.orText(m.getMessageType()), deleted ? null : m.getStickerKey(),
                deleted ? null : UploadUrls.current(m.getMediaUrl()), deleted ? null : m.getMediaWidth(),
                deleted ? null : m.getMediaHeight(), reply, deleted, m.getEditedAt(), deleted ? List.of() : reacts);
    }
}
