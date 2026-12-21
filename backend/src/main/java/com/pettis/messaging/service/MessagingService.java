// Direct messages, read marks and blocking.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.DirectMessageRateLimiter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.repository.CommunityUserRepository;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.messaging.dto.MessagingDtos.*;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.model.ChatScope;
import com.pettis.messaging.model.DirectConversation;
import com.pettis.messaging.model.DirectMessage;
import com.pettis.messaging.model.MessageReaction;
import com.pettis.messaging.model.UserBlock;
import com.pettis.messaging.repository.DirectConversationRepository;
import com.pettis.messaging.repository.DirectMessageRepository;
import com.pettis.messaging.repository.MessageReactionRepository;
import com.pettis.messaging.repository.UserBlockRepository;
import static com.pettis.communities.service.CommunitySupport.countMap;
import static com.pettis.communities.service.CommunitySupport.sameUser;
import static com.pettis.communities.service.CommunitySupport.userRef;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 * Direct messages between pet owners (Module 2, Mashia). Separate from the AI assistant (chat_messages).
 * <ul>
 *   <li>One conversation per pair of users, whichever of them starts it (the pair is stored lowest id first).</li>
 *   <li>A conversation the caller is not part of is a 404.</li>
 *   <li>Nobody can message themselves; at most 30 messages per user per minute (429).</li>
 *   <li>Blocking: a message to someone who blocked you is refused with the generic {@link #UNDELIVERED} answer,
 *       which never says why. The blocker sees the conversation as blocked and can unblock it.</li>
 *   <li>People search matches display names only and returns id and display name only.</li>
 *   <li>Messenger upgrade: TEXT, STICKER, IMAGE and VIDEO messages (ChatSupport.validate), replies to a message of
 *       the same conversation, unsend of one's own messages (content cleared, "This message was removed"), one
 *       emoji reaction per person per message, "Delivered" when the recipient is online, and live pushes plus
 *       notifications through ChatRealtime after every change.</li>
 * </ul>
 */
@Service
public class MessagingService {

    public static final String NOT_FOUND = "Conversation not found";
    public static final String UNDELIVERED = "Message could not be delivered";
    public static final int DEFAULT_MESSAGES = 30;
    public static final int MAX_MESSAGES = 100;
    public static final int PREVIEW_LENGTH = 80;
    public static final int SEARCH_MIN = 2;
    public static final int SEARCH_MAX_LENGTH = 60;
    public static final int SEARCH_RESULTS = 10;

    private final DirectConversationRepository conversations;
    private final DirectMessageRepository messages;
    private final UserBlockRepository blocks;
    private final CommunityUserRepository users;
    private final DirectMessageRateLimiter limiter;
    private final MessageReactionRepository reactions;
    private final ChatMediaService media;
    private final ChatRealtime realtime;
    private final Supplier<Instant> clock;

    @Autowired
    public MessagingService(DirectConversationRepository conversations, DirectMessageRepository messages,
                            UserBlockRepository blocks, CommunityUserRepository users,
                            DirectMessageRateLimiter limiter, MessageReactionRepository reactions,
                            ChatMediaService media, ChatRealtime realtime) {
        this(conversations, messages, blocks, users, limiter, reactions, media, realtime, Instant::now);
    }

    /** For tests. */
    public MessagingService(DirectConversationRepository conversations, DirectMessageRepository messages,
                            UserBlockRepository blocks, CommunityUserRepository users,
                            DirectMessageRateLimiter limiter, MessageReactionRepository reactions,
                            ChatMediaService media, ChatRealtime realtime, Supplier<Instant> clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.blocks = blocks;
        this.users = users;
        this.limiter = limiter;
        this.reactions = reactions;
        this.media = media;
        this.realtime = realtime;
        this.clock = clock;
    }

    // ---------- conversations ----------

    /** Returns the existing conversation with that user, or starts one. */
    @Transactional
    public ConversationView startConversation(User me, StartConversationRequest req) {
        Long otherId = req.userId();
        if (otherId.equals(me.getId())) {
            throw new CommunityFieldException("userId", "You cannot message yourself");
        }
        User other = users.findById(otherId).orElseThrow(() -> ApiException.notFound("User not found"));
        long a = Math.min(me.getId(), other.getId());
        long b = Math.max(me.getId(), other.getId());
        DirectConversation c = conversations.findPair(a, b).orElseGet(() -> create(me, other, a));
        return toViews(me, List.of(c)).get(0);
    }

    private DirectConversation create(User me, User other, long lowId) {
        DirectConversation c = new DirectConversation();
        c.setUserA(me.getId() == lowId ? me : other);
        c.setUserB(me.getId() == lowId ? other : me);
        c.setStartedById(me.getId());
        c.setCreatedAt(clock.get());
        // uq_direct_conversations_pair guards the rare case of both users opening the chat at the same moment
        return conversations.saveAndFlush(c);
    }

    /** The caller's conversations, newest activity first, with a preview and unread count. */
    @Transactional(readOnly = true)
    public List<ConversationView> listConversations(User me) {
        return toViews(me, conversations.findForUser(me.getId()));
    }

    @Transactional(readOnly = true)
    public UnreadCount unreadCount(User me) {
        return new UnreadCount(messages.countUnreadTotal(me.getId()));
    }

    // ---------- messages ----------

    /**
     * Messages oldest first. afterId: only newer messages (polling). beforeId: the page before that message
     * ("load older"). Neither: the newest page. size 1-100, default 30.
     */
    @Transactional(readOnly = true)
    public MessagePage messages(User me, Long conversationId, Long afterId, Long beforeId, Integer size) {
        DirectConversation c = require(me, conversationId);
        int n = size == null ? DEFAULT_MESSAGES : size;
        if (n < 1 || n > MAX_MESSAGES) {
            throw new CommunityFieldException("size", "Size must be between 1 and " + MAX_MESSAGES);
        }
        if (afterId != null) {
            List<DirectMessage> newer = messages.findAfter(c.getId(), afterId, PageRequest.of(0, n));
            return new MessagePage(toViews(newer, me), false);
        }
        List<DirectMessage> page = beforeId != null
                ? messages.findBefore(c.getId(), beforeId, PageRequest.of(0, n + 1))
                : messages.findLatest(c.getId(), PageRequest.of(0, n + 1));
        boolean hasOlder = page.size() > n;
        List<DirectMessage> shown = new ArrayList<>(page.subList(0, Math.min(n, page.size())));
        Collections.reverse(shown);
        return new MessagePage(toViews(shown, me), hasOlder);
    }

    /**
     * Sends a message. If the caller blocked the other person they must unblock first; if the other person blocked
     * the caller the answer is the generic {@link #UNDELIVERED} and nothing is stored.
     */
    @Transactional
    public MessageView send(User me, Long conversationId, SendMessageRequest req) {
        DirectConversation c = require(me, conversationId);
        User other = otherUser(c, me);
        ChatSupport.Content content = ChatSupport.validate(req, media);
        Long replyTo = req.replyToMessageId();
        if (replyTo != null) {
            DirectMessage quoted = messages.findById(replyTo).orElse(null);
            if (quoted == null || !quoted.getConversation().getId().equals(c.getId())) {
                throw new CommunityFieldException("replyToMessageId", "You can only reply to a message in this chat");
            }
        }
        if (blocks.findPair(me.getId(), other.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "You blocked this person. Unblock them to send a message.");
        }
        if (blocks.findPair(other.getId(), me.getId()).isPresent()) {
            throw new ApiException(HttpStatus.FORBIDDEN, UNDELIVERED);
        }
        limiter.check(me.getId()); // last, so a refused message never uses up the quota

        Instant now = clock.get();
        DirectMessage m = new DirectMessage();
        m.setConversation(c);
        m.setSender(me);
        m.setBody(content.body());
        m.setMessageType(content.type());
        m.setStickerKey(content.stickerKey());
        m.setMediaUrl(content.mediaUrl());
        m.setMediaPublicId(content.mediaPublicId());
        m.setMediaWidth(content.mediaWidth());
        m.setMediaHeight(content.mediaHeight());
        m.setReplyToMessageId(replyTo);
        m.setCreatedAt(now);
        if (realtime.presence().isOnline(other.getId())) {
            m.setDeliveredAt(now);
        }
        DirectMessage saved = messages.saveAndFlush(m);
        c.setLastMessageAt(now);
        conversations.saveAndFlush(c);
        realtime.directMessage(c, me, other, viewer -> toViews(List.of(saved), viewer).get(0),
                ChatSupport.preview(saved.getMessageType(), saved.getBody(), false, PREVIEW_LENGTH));
        return toViews(List.of(saved), me).get(0);
    }

    /** Marks everything the other person sent in this conversation as read, and tells them ("Seen"). */
    @Transactional
    public ReadResult markRead(User me, Long conversationId) {
        DirectConversation c = require(me, conversationId);
        Instant now = clock.get();
        int marked = messages.markRead(c.getId(), me.getId(), now);
        if (marked > 0) {
            realtime.directRead(c, me, otherUser(c, me), now);
        } else {
            realtime.notifications().markGroupRead(me.getId(), ChatRealtime.dmGroup(c.getId()));
        }
        return new ReadResult(marked);
    }

    /**
     * Unsend: only the sender, and only once. The text, sticker and media link are cleared, so the content is gone
     * for both people; the bubble stays as "This message was removed".
     */
    @Transactional
    public MessageView unsend(User me, Long messageId) {
        DirectMessage m = requireMessage(me, messageId);
        if (!sameUser(m.getSender(), me)) {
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

    /** One reaction per person: a new emoji replaces the old one, the same emoji removes it. */
    @Transactional
    public MessageView react(User me, Long messageId, ReactionRequest req) {
        String emoji = ChatSupport.requireReaction(req.emoji());
        DirectMessage m = requireMessage(me, messageId);
        if (m.isDeleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "This message was removed");
        }
        toggleReaction(reactions, ChatScope.DIRECT, m.getId(), me, emoji, clock.get());
        return pushUpdate(m, me);
    }

    /** The other person is typing (STOMP only, never stored). Silently ignored when not a participant. */
    @Transactional(readOnly = true)
    public void typing(User me, Long conversationId, boolean typing) {
        conversations.findForParticipant(conversationId, me.getId())
                .ifPresent(c -> realtime.directTyping(c, me, otherUser(c, me), typing));
    }

    /** One reaction per user and message: same emoji = remove, other emoji = replace. */
    static void toggleReaction(MessageReactionRepository repo, ChatScope scope, Long messageId, User me, String emoji,
                               Instant now) {
        MessageReaction existing = repo.findMine(scope, messageId, me.getId()).orElse(null);
        if (existing != null && existing.getEmoji().equals(emoji)) {
            repo.delete(existing);
            return;
        }
        MessageReaction r = existing != null ? existing : new MessageReaction();
        r.setScope(scope);
        r.setMessageId(messageId);
        r.setUser(me);
        r.setEmoji(emoji);
        r.setCreatedAt(now);
        repo.saveAndFlush(r); // uq_message_reactions_one_per_user guards a double click
    }

    private MessageView pushUpdate(DirectMessage m, User me) {
        DirectConversation c = m.getConversation();
        User other = otherUser(c, me);
        realtime.directUpdate(me, other, viewer -> toViews(List.of(m), viewer).get(0));
        return toViews(List.of(m), me).get(0);
    }

    /** A message of a conversation the caller is part of, or a 404. */
    private DirectMessage requireMessage(User me, Long messageId) {
        DirectMessage m = messages.findDetail(messageId).orElseThrow(() -> ApiException.notFound("Message not found"));
        DirectConversation c = m.getConversation();
        if (!Objects.equals(c.getUserA().getId(), me.getId()) && !Objects.equals(c.getUserB().getId(), me.getId())) {
            throw ApiException.notFound("Message not found");
        }
        return m;
    }

    // ---------- people ----------

    /** Other users whose display name contains the query (2-60 characters), at most 10, alphabetical. */
    @Transactional(readOnly = true)
    public List<PersonView> searchPeople(User me, String query) {
        String q = CommunitySupport.clean(query);
        if (q == null || q.length() < SEARCH_MIN) {
            throw new CommunityFieldException("query", "Type at least " + SEARCH_MIN + " characters of a name");
        }
        if (q.length() > SEARCH_MAX_LENGTH) {
            throw new CommunityFieldException("query", "Search must be at most " + SEARCH_MAX_LENGTH + " characters");
        }
        List<User> found = users.searchByDisplayName(me.getId(), CommunitySupport.likePattern(q),
                PageRequest.of(0, SEARCH_RESULTS));
        Set<Long> blocked = blockedAmong(me, found.stream().map(User::getId).toList());
        return found.stream()
                .filter(u -> !sameUser(u, me))
                .limit(SEARCH_RESULTS)
                .map(u -> new PersonView(u.getId(), u.getFullName(), blocked.contains(u.getId())))
                .toList();
    }

    // ---------- blocking ----------

    @Transactional
    public BlockStatus block(User me, Long userId) {
        if (userId.equals(me.getId())) {
            throw ApiException.badRequest("You cannot block yourself");
        }
        User other = users.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        if (blocks.findPair(me.getId(), other.getId()).isEmpty()) {
            UserBlock b = new UserBlock();
            b.setBlocker(me);
            b.setBlocked(other);
            b.setCreatedAt(clock.get());
            blocks.saveAndFlush(b); // uq_user_blocks_pair guards a simultaneous double click
        }
        return new BlockStatus(other.getId(), true);
    }

    @Transactional
    public BlockStatus unblock(User me, Long userId) {
        blocks.findPair(me.getId(), userId).ifPresent(blocks::delete);
        return new BlockStatus(userId, false);
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: access check, returns 404 unless the person is in the conversation =====
    private DirectConversation require(User me, Long id) {
        return conversations.findForParticipant(id, me.getId()).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    private static User otherUser(DirectConversation c, User me) {
        return sameUser(c.getUserA(), me) ? c.getUserB() : c.getUserA();
    }

    private Set<Long> blockedAmong(User me, List<Long> ids) {
        return ids.isEmpty() ? Set.of() : new HashSet<>(blocks.blockedAmong(me.getId(), ids));
    }

    private List<ConversationView> toViews(User me, List<DirectConversation> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(DirectConversation::getId).toList();
        Map<Long, DirectMessage> last = messages.findLastMessages(ids).stream()
                .collect(Collectors.toMap(m -> m.getConversation().getId(), Function.identity(), (x, y) -> x));
        Map<Long, Long> unread = countMap(messages.countUnread(me.getId(), ids));
        Set<Long> blocked = blockedAmong(me, list.stream().map(c -> otherUser(c, me).getId()).toList());
        return list.stream().map(c -> {
            User other = otherUser(c, me);
            DirectMessage m = last.get(c.getId());
            return new ConversationView(c.getId(), userRef(other),
                    m == null ? null : ChatSupport.preview(m.getMessageType(), m.getBody(), m.isDeleted(), PREVIEW_LENGTH),
                    m != null && sameUser(m.getSender(), me), c.getLastMessageAt(),
                    unread.getOrDefault(c.getId(), 0L), blocked.contains(other.getId()), c.getCreatedAt());
        }).toList();
    }

    /** Views with reactions and reply quotes, loaded for the whole page at once (no N+1). */
    private List<MessageView> toViews(List<DirectMessage> list, User me) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(DirectMessage::getId).toList();
        Map<Long, List<ReactionSummary>> reacts = ChatSupport.reactions(reactions, ChatScope.DIRECT, ids, me.getId());
        Set<Long> replyIds = new HashSet<>();
        for (DirectMessage m : list) {
            if (m.getReplyToMessageId() != null) {
                replyIds.add(m.getReplyToMessageId());
            }
        }
        Map<Long, DirectMessage> quoted = replyIds.isEmpty() ? Map.of() : messages.findWithSender(replyIds).stream()
                .collect(Collectors.toMap(DirectMessage::getId, Function.identity(), (x, y) -> x));
        return list.stream().map(m -> toView(m, me, reacts.getOrDefault(m.getId(), List.of()),
                m.getReplyToMessageId() == null ? null : quoted.get(m.getReplyToMessageId()))).toList();
    }

    private static MessageView toView(DirectMessage m, User me, List<ReactionSummary> reacts, DirectMessage quoted) {
        boolean deleted = m.isDeleted();
        ReplyPreview reply = quoted == null ? null : new ReplyPreview(quoted.getId(), userRef(quoted.getSender()),
                ChatMessageType.orText(quoted.getMessageType()),
                ChatSupport.preview(quoted.getMessageType(), quoted.getBody(), quoted.isDeleted(), PREVIEW_LENGTH),
                quoted.isDeleted());
        return new MessageView(m.getId(), m.getConversation().getId(), userRef(m.getSender()),
                sameUser(m.getSender(), me), deleted ? "" : m.getBody(), m.getCreatedAt(), m.getReadAt(),
                ChatMessageType.orText(m.getMessageType()), deleted ? null : m.getStickerKey(),
                deleted ? null : UploadUrls.current(m.getMediaUrl()), deleted ? null : m.getMediaWidth(),
                deleted ? null : m.getMediaHeight(), reply, deleted, m.getEditedAt(),
                m.getDeliveredAt() != null ? m.getDeliveredAt() : m.getReadAt(), deleted ? List.of() : reacts);
    }

    /** The user just connected: everything waiting for them is now "Delivered". */
    @Transactional
    public int markDelivered(Long userId) {
        return messages.markDelivered(userId, clock.get());
    }

    /** Ids of the users the caller has a conversation with (for presence). */
    @Transactional(readOnly = true)
    public Collection<Long> partnerIds(User me) {
        return conversations.findForUser(me.getId()).stream().map(c -> otherUser(c, me).getId()).toList();
    }
}
