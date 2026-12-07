package com.pettis.service;

import static com.pettis.service.CommunitySupport.countMap;
import static com.pettis.service.CommunitySupport.sameUser;
import static com.pettis.service.CommunitySupport.trimToNull;
import static com.pettis.service.CommunitySupport.userRef;

import com.pettis.dto.MessagingDtos.*;
import com.pettis.exception.ApiException;
import com.pettis.exception.CommunityFieldException;
import com.pettis.model.DirectConversation;
import com.pettis.model.DirectMessage;
import com.pettis.model.User;
import com.pettis.model.UserBlock;
import com.pettis.repository.CommunityUserRepository;
import com.pettis.repository.DirectConversationRepository;
import com.pettis.repository.DirectMessageRepository;
import com.pettis.repository.UserBlockRepository;
import java.time.Instant;
import java.util.ArrayList;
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
 * Direct messages between pet owners (Module 2, Mashia). Separate from the AI assistant (chat_messages).
 * <ul>
 *   <li>One conversation per pair of users, whichever of them starts it (the pair is stored lowest id first).</li>
 *   <li>A conversation the caller is not part of is a 404.</li>
 *   <li>Nobody can message themselves; at most 30 messages per user per minute (429).</li>
 *   <li>Blocking: a message to someone who blocked you is refused with the generic {@link #UNDELIVERED} answer,
 *       which never says why. The blocker sees the conversation as blocked and can unblock it.</li>
 *   <li>People search matches display names only and returns id and display name only.</li>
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
    private final Supplier<Instant> clock;

    @Autowired
    public MessagingService(DirectConversationRepository conversations, DirectMessageRepository messages,
                            UserBlockRepository blocks, CommunityUserRepository users,
                            DirectMessageRateLimiter limiter) {
        this(conversations, messages, blocks, users, limiter, Instant::now);
    }

    /** For tests. */
    public MessagingService(DirectConversationRepository conversations, DirectMessageRepository messages,
                            UserBlockRepository blocks, CommunityUserRepository users,
                            DirectMessageRateLimiter limiter, Supplier<Instant> clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.blocks = blocks;
        this.users = users;
        this.limiter = limiter;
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
            return new MessagePage(newer.stream().map(m -> toView(m, me)).toList(), false);
        }
        List<DirectMessage> page = beforeId != null
                ? messages.findBefore(c.getId(), beforeId, PageRequest.of(0, n + 1))
                : messages.findLatest(c.getId(), PageRequest.of(0, n + 1));
        boolean hasOlder = page.size() > n;
        List<DirectMessage> shown = new ArrayList<>(page.subList(0, Math.min(n, page.size())));
        Collections.reverse(shown);
        return new MessagePage(shown.stream().map(m -> toView(m, me)).toList(), hasOlder);
    }

    /**
     * Sends a message. If the caller blocked the other person they must unblock first; if the other person blocked
     * the caller the answer is the generic {@link #UNDELIVERED} and nothing is stored.
     */
    @Transactional
    public MessageView send(User me, Long conversationId, SendMessageRequest req) {
        DirectConversation c = require(me, conversationId);
        User other = otherUser(c, me);
        String body = trimToNull(req.body());
        if (body == null) {
            throw new CommunityFieldException("body", "Message cannot be empty");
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
        m.setBody(body);
        m.setCreatedAt(now);
        DirectMessage saved = messages.saveAndFlush(m);
        c.setLastMessageAt(now);
        conversations.saveAndFlush(c);
        return toView(saved, me);
    }

    /** Marks everything the other person sent in this conversation as read. */
    @Transactional
    public ReadResult markRead(User me, Long conversationId) {
        DirectConversation c = require(me, conversationId);
        return new ReadResult(messages.markRead(c.getId(), me.getId(), clock.get()));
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
                    m == null ? null : CommunitySupport.preview(m.getBody(), PREVIEW_LENGTH),
                    m != null && sameUser(m.getSender(), me), c.getLastMessageAt(),
                    unread.getOrDefault(c.getId(), 0L), blocked.contains(other.getId()), c.getCreatedAt());
        }).toList();
    }

    private static MessageView toView(DirectMessage m, User me) {
        return new MessageView(m.getId(), m.getConversation().getId(), userRef(m.getSender()),
                sameUser(m.getSender(), me), m.getBody(), m.getCreatedAt(), m.getReadAt());
    }
}
