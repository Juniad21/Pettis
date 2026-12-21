package com.pettis;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.ChatUploadRateLimiter;
import com.pettis.common.ratelimit.CommunityThreadRateLimiter;
import com.pettis.common.ratelimit.DirectMessageRateLimiter;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.communities.repository.CommunityPostRepository;
import com.pettis.communities.repository.CommunityRepository;
import com.pettis.communities.repository.CommunityThreadRepository;
import com.pettis.communities.repository.CommunityUserRepository;
import com.pettis.communities.service.CommunityService;
import com.pettis.communities.service.DiscussionService;
import com.pettis.messaging.dto.ChatDtos.RealtimeEvent;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.model.CommunityChatRead;
import com.pettis.messaging.model.DirectConversation;
import com.pettis.messaging.model.DirectMessage;
import com.pettis.messaging.model.MessageReaction;
import com.pettis.messaging.model.UserBlock;
import com.pettis.messaging.model.UserPresence;
import com.pettis.messaging.repository.CommunityChatMessageRepository;
import com.pettis.messaging.repository.CommunityChatReadRepository;
import com.pettis.messaging.repository.DirectConversationRepository;
import com.pettis.messaging.repository.DirectMessageRepository;
import com.pettis.messaging.repository.MessageReactionRepository;
import com.pettis.messaging.repository.UserBlockRepository;
import com.pettis.messaging.repository.UserPresenceRepository;
import com.pettis.messaging.service.ChatMediaService;
import com.pettis.messaging.service.ChatReadMarkers;
import com.pettis.messaging.service.ChatRealtime;
import com.pettis.messaging.service.CommunityActivityHub;
import com.pettis.messaging.service.CommunityChatService;
import com.pettis.messaging.service.MessagingService;
import com.pettis.messaging.service.PresenceService;
import com.pettis.messaging.service.RealtimeGateway;
import com.pettis.notifications.model.UserNotification;
import com.pettis.notifications.repository.UserNotificationRepository;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.Optional;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * In-memory fakes for the Communities and Messaging unit tests (no Spring, no database, no network). Alice, Bob and
 * Carol are users with an email and a phone, so tests can check those never leak. The fake repositories answer the
 * custom queries the way the JPQL does and fail the test on any other call. The clock is a field tests can move.
 */
final class CommunityFakes {

    final User alice = user(1L, "Alice Rahman");
    final User bob = user(2L, "Bob Karim");
    final User carol = user(3L, "Carol Das");
    final List<User> users = new ArrayList<>(List.of(alice, bob, carol));

    final List<Community> communities = new ArrayList<>();
    final List<CommunityMember> members = new ArrayList<>();
    final List<CommunityThread> threads = new ArrayList<>();
    final List<CommunityPost> posts = new ArrayList<>();
    final List<DirectConversation> conversations = new ArrayList<>();
    final List<DirectMessage> messages = new ArrayList<>();
    final List<UserBlock> blocks = new ArrayList<>();
    final List<MessageReaction> reactions = new ArrayList<>();
    final List<CommunityChatMessage> roomMessages = new ArrayList<>();
    final List<CommunityChatRead> reads = new ArrayList<>();
    final List<UserPresence> presenceRows = new ArrayList<>();
    final List<UserNotification> notifications = new ArrayList<>();
    /** Every realtime push: target ("user:1", "room:5" or "presence"), destination and the event. */
    final List<Pushed> pushes = new ArrayList<>();
    private long nextId = 100;

    record Pushed(String target, String destination, RealtimeEvent event) {}

    static final String BACKEND = "http://localhost:8080";

    Instant now = Instant.parse("2026-12-06T10:00:00Z");

    final CommunityService communityService;
    final DiscussionService discussions;
    final MessagingService messaging;
    final CommunityUserRepository userRepo;
    final RealtimeGateway gateway;
    final PresenceService presence;
    final NotificationCenter notificationCenter;
    final ChatRealtime realtime;
    final ChatMediaService media;
    final ChatReadMarkers markers;
    final CommunityChatService chat;

    CommunityFakes() {
        CommunityRepository communityRepo = fake(CommunityRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "existsByNameIgnoreCase" -> communities.stream().anyMatch(c -> c.getName().equalsIgnoreCase((String) args[0]));
            case "existsBySlug" -> communities.stream().anyMatch(c -> c.getSlug().equals(args[0]));
            case "search" -> page(communities.stream()
                    .filter(c -> ((Collection<?>) args[0]).contains(c.getTopic()) && matches(c, (String) args[1])),
                    Comparator.comparing(Community::getName), (Pageable) args[2]);
            case "searchMine" -> page(communities.stream()
                    .filter(c -> ((Collection<?>) args[1]).contains(c.getTopic()) && matches(c, (String) args[2])
                            && membership(c.getId(), ((User) args[0]).getId()) != null),
                    Comparator.comparing(Community::getName), (Pageable) args[3]);
            case "findDetail" -> communities.stream().filter(c -> c.getId().equals(args[0])).findFirst();
            case "save", "saveAndFlush" -> save(communities, (Community) args[0], Community::getId, Community::setId);
            case "delete" -> {
                Community c = (Community) args[0];
                communities.remove(c);
                members.removeIf(x -> x.getCommunity() == c); // ON DELETE CASCADE
                List<CommunityThread> gone = threads.stream().filter(t -> t.getCommunity() == c).toList();
                threads.removeAll(gone);
                posts.removeIf(p -> gone.contains(p.getThread()));
                yield null;
            }
            case "count" -> (long) communities.size();
            default -> unexpected(m.getName());
        });

        CommunityMemberRepository memberRepo = fake(CommunityMemberRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findMembership" -> java.util.Optional.ofNullable(membership((Long) args[0], (Long) args[1]));
            case "findMembers" -> members.stream().filter(x -> x.getCommunity().getId().equals(args[0]))
                    .sorted(Comparator.comparing((CommunityMember x) -> x.getRole().ordinal())
                            .thenComparing(CommunityMember::getJoinedAt).thenComparing(CommunityMember::getId))
                    .toList();
            case "countMembers" -> members.stream().filter(x -> x.getCommunity().getId().equals(args[0])).count();
            case "countByCommunityIds" -> counts(members.stream()
                    .filter(x -> ((Collection<?>) args[0]).contains(x.getCommunity().getId()))
                    .map(x -> x.getCommunity().getId()));
            case "rolesOf" -> members.stream()
                    .filter(x -> x.getUser().getId().equals(args[0])
                            && ((Collection<?>) args[1]).contains(x.getCommunity().getId()))
                    .map(x -> new Object[] {x.getCommunity().getId(), x.getRole()}).toList();
            case "save", "saveAndFlush" -> save(members, (CommunityMember) args[0], CommunityMember::getId,
                    CommunityMember::setId);
            case "delete" -> members.remove(args[0]) ? null : null;
            default -> unexpected(m.getName());
        });

        CommunityThreadRepository threadRepo = fake(CommunityThreadRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findForCommunity" -> page(threads.stream().filter(t -> t.getCommunity().getId().equals(args[0])),
                    Comparator.comparing(CommunityThread::isPinned).reversed()
                            .thenComparing(CommunityThread::getLastActivityAt, Comparator.reverseOrder())
                            .thenComparing(CommunityThread::getId, Comparator.reverseOrder()),
                    (Pageable) args[1]);
            case "findDetail" -> threads.stream().filter(t -> t.getId().equals(args[0])).findFirst();
            case "countByCommunityIds" -> counts(threads.stream()
                    .filter(t -> ((Collection<?>) args[0]).contains(t.getCommunity().getId()))
                    .map(t -> t.getCommunity().getId()));
            case "save", "saveAndFlush" -> save(threads, (CommunityThread) args[0], CommunityThread::getId,
                    CommunityThread::setId);
            default -> unexpected(m.getName());
        });

        CommunityPostRepository postRepo = fake(CommunityPostRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findForThread" -> page(posts.stream().filter(p -> p.getThread().getId().equals(args[0])),
                    Comparator.comparing(CommunityPost::getCreatedAt).thenComparing(CommunityPost::getId),
                    (Pageable) args[1]);
            case "findDetail" -> posts.stream().filter(p -> p.getId().equals(args[0])).findFirst();
            case "countRepliesByThreadIds" -> counts(posts.stream()
                    .filter(p -> ((Collection<?>) args[0]).contains(p.getThread().getId()) && !p.isDeleted())
                    .map(p -> p.getThread().getId()));
            case "save", "saveAndFlush" -> save(posts, (CommunityPost) args[0], CommunityPost::getId,
                    CommunityPost::setId);
            default -> unexpected(m.getName());
        });

        DirectConversationRepository conversationRepo = fake(DirectConversationRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findPair" -> conversations.stream().filter(c -> c.getUserA().getId().equals(args[0])
                    && c.getUserB().getId().equals(args[1])).findFirst();
            case "findForParticipant" -> conversations.stream().filter(c -> c.getId().equals(args[0])
                    && (c.getUserA().getId().equals(args[1]) || c.getUserB().getId().equals(args[1]))).findFirst();
            case "findForUser" -> conversations.stream()
                    .filter(c -> (c.getUserA().getId().equals(args[0]) || c.getUserB().getId().equals(args[0]))
                            && (c.getLastMessageAt() != null || Objects.equals(c.getStartedById(), args[0])))
                    .sorted(Comparator.comparing((DirectConversation c) ->
                                    c.getLastMessageAt() != null ? c.getLastMessageAt() : c.getCreatedAt())
                            .thenComparing(DirectConversation::getId).reversed())
                    .toList();
            case "save", "saveAndFlush" -> {
                DirectConversation c = (DirectConversation) args[0];
                if (c.getId() == null && conversations.stream().anyMatch(x ->
                        x.getUserA().getId().equals(c.getUserA().getId())
                                && x.getUserB().getId().equals(c.getUserB().getId()))) {
                    throw new AssertionError("Duplicate conversation for one pair (unique constraint)");
                }
                yield save(conversations, c, DirectConversation::getId, DirectConversation::setId);
            }
            default -> unexpected(m.getName());
        });

        DirectMessageRepository messageRepo = fake(DirectMessageRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findLatest" -> limit(inConversation((Long) args[0])
                    .sorted(Comparator.comparing(DirectMessage::getId).reversed()), (Pageable) args[1]);
            case "findBefore" -> limit(inConversation((Long) args[0]).filter(x -> x.getId() < (Long) args[1])
                    .sorted(Comparator.comparing(DirectMessage::getId).reversed()), (Pageable) args[2]);
            case "findAfter" -> limit(inConversation((Long) args[0]).filter(x -> x.getId() > (Long) args[1])
                    .sorted(Comparator.comparing(DirectMessage::getId)), (Pageable) args[2]);
            case "findLastMessages" -> messages.stream()
                    .filter(x -> ((Collection<?>) args[0]).contains(x.getConversation().getId()))
                    .collect(Collectors.toMap(x -> x.getConversation().getId(), Function.identity(),
                            (x, y) -> x.getId() > y.getId() ? x : y))
                    .values().stream().toList();
            case "countUnread" -> counts(messages.stream()
                    .filter(x -> ((Collection<?>) args[1]).contains(x.getConversation().getId())
                            && unreadFor(x, (Long) args[0]))
                    .map(x -> x.getConversation().getId()));
            case "countUnreadTotal" -> messages.stream()
                    .filter(x -> participant(x.getConversation(), (Long) args[0]) && unreadFor(x, (Long) args[0]))
                    .count();
            case "findDetail", "findById" -> messages.stream().filter(x -> x.getId().equals(args[0])).findFirst();
            case "findWithSender" -> messages.stream()
                    .filter(x -> ((Collection<?>) args[0]).contains(x.getId())).toList();
            case "markDelivered" -> {
                int n = 0;
                for (DirectMessage x : messages) {
                    if (x.getDeliveredAt() == null && x.getReadAt() == null && !x.getSender().getId().equals(args[0])
                            && participant(x.getConversation(), (Long) args[0])) {
                        x.setDeliveredAt((Instant) args[1]);
                        n++;
                    }
                }
                yield n;
            }
            case "markRead" -> {
                int n = 0;
                for (DirectMessage x : messages) {
                    if (x.getConversation().getId().equals(args[0]) && !x.getSender().getId().equals(args[1])
                            && x.getReadAt() == null) {
                        x.setReadAt((Instant) args[2]);
                        n++;
                    }
                }
                yield n;
            }
            case "save", "saveAndFlush" -> save(messages, (DirectMessage) args[0], DirectMessage::getId,
                    DirectMessage::setId);
            default -> unexpected(m.getName());
        });

        UserBlockRepository blockRepo = fake(UserBlockRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findPair" -> blocks.stream().filter(b -> b.getBlocker().getId().equals(args[0])
                    && b.getBlocked().getId().equals(args[1])).findFirst();
            case "blockedAmong" -> blocks.stream().filter(b -> b.getBlocker().getId().equals(args[0])
                    && ((Collection<?>) args[1]).contains(b.getBlocked().getId()))
                    .map(b -> b.getBlocked().getId()).toList();
            case "save", "saveAndFlush" -> save(blocks, (UserBlock) args[0], UserBlock::getId, UserBlock::setId);
            case "delete" -> blocks.remove(args[0]) ? null : null;
            default -> unexpected(m.getName());
        });

        userRepo = fake(CommunityUserRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findById" -> users.stream().filter(u -> u.getId().equals(args[0])).findFirst();
            case "findFirstByOrderByIdAsc" -> users.stream().min(Comparator.comparing(User::getId));
            case "searchByDisplayName" -> {
                String inner = ((String) args[1]).replaceAll("^%|%$", "")
                        .replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\");
                yield limit(users.stream().filter(u -> !u.getId().equals(args[0])
                                && u.getFullName().toLowerCase().contains(inner))
                        .sorted(Comparator.comparing(User::getFullName)), (Pageable) args[2]);
            }
            default -> unexpected(m.getName());
        });

        MessageReactionRepository reactionRepo = fake(MessageReactionRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findMine" -> reactions.stream().filter(r -> r.getScope() == args[0]
                    && r.getMessageId().equals(args[1]) && r.getUser().getId().equals(args[2])).findFirst();
            case "findRows" -> reactions.stream().filter(r -> r.getScope() == args[0]
                    && ((Collection<?>) args[1]).contains(r.getMessageId()))
                    .sorted(Comparator.comparing(MessageReaction::getId))
                    .map(r -> new Object[] {r.getMessageId(), r.getEmoji(), r.getUser().getId()}).toList();
            case "save", "saveAndFlush" -> {
                MessageReaction r = (MessageReaction) args[0];
                if (r.getId() == null && reactions.stream().anyMatch(x -> x.getScope() == r.getScope()
                        && x.getMessageId().equals(r.getMessageId()) && x.getUser().getId().equals(r.getUser().getId()))) {
                    throw new AssertionError("Two reactions by one user on one message (unique constraint)");
                }
                yield save(reactions, r, MessageReaction::getId, MessageReaction::setId);
            }
            case "delete" -> reactions.remove(args[0]) ? null : null;
            default -> unexpected(m.getName());
        });

        CommunityChatMessageRepository roomRepo = fake(CommunityChatMessageRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findLatest" -> limit(inRoom((Long) args[0])
                    .sorted(Comparator.comparing(CommunityChatMessage::getId).reversed()), (Pageable) args[1]);
            case "findBefore" -> limit(inRoom((Long) args[0]).filter(x -> x.getId() < (Long) args[1])
                    .sorted(Comparator.comparing(CommunityChatMessage::getId).reversed()), (Pageable) args[2]);
            case "findAfter" -> limit(inRoom((Long) args[0]).filter(x -> x.getId() > (Long) args[1])
                    .sorted(Comparator.comparing(CommunityChatMessage::getId)), (Pageable) args[2]);
            case "findDetail", "findById" -> roomMessages.stream().filter(x -> x.getId().equals(args[0])).findFirst();
            case "findWithSender" -> roomMessages.stream()
                    .filter(x -> ((Collection<?>) args[0]).contains(x.getId())).toList();
            case "findLastMessages" -> roomMessages.stream()
                    .filter(x -> ((Collection<?>) args[0]).contains(x.getCommunity().getId()))
                    .collect(Collectors.toMap(x -> x.getCommunity().getId(), Function.identity(),
                            (x, y) -> x.getId() > y.getId() ? x : y))
                    .values().stream().toList();
            case "findMaxId" -> inRoom((Long) args[0]).map(CommunityChatMessage::getId)
                    .max(Comparator.naturalOrder()).orElse(null);
            case "countUnread" -> counts(roomMessages.stream()
                    .filter(x -> ((Collection<?>) args[1]).contains(x.getCommunity().getId())
                            && !x.getSender().getId().equals(args[0]) && x.getDeletedAt() == null
                            && reads.stream().noneMatch(r -> r.getCommunityId().equals(x.getCommunity().getId())
                                    && r.getUserId().equals(args[0]) && r.getLastReadMessageId() >= x.getId()))
                    .map(x -> x.getCommunity().getId()));
            case "countByCommunityId" -> inRoom((Long) args[0]).count();
            case "save", "saveAndFlush" -> save(roomMessages, (CommunityChatMessage) args[0],
                    CommunityChatMessage::getId, CommunityChatMessage::setId);
            default -> unexpected(m.getName());
        });

        CommunityChatReadRepository readRepo = fake(CommunityChatReadRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findByCommunityIdAndUserId" -> reads.stream().filter(r -> r.getCommunityId().equals(args[0])
                    && r.getUserId().equals(args[1])).findFirst();
            case "save", "saveAndFlush" -> save(reads, (CommunityChatRead) args[0], CommunityChatRead::getId,
                    CommunityChatRead::setId);
            default -> unexpected(m.getName());
        });

        UserPresenceRepository presenceRepo = fake(UserPresenceRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findById" -> presenceRows.stream().filter(p -> p.getUserId().equals(args[0])).findFirst();
            case "findByUserIdIn" -> presenceRows.stream()
                    .filter(p -> ((Collection<?>) args[0]).contains(p.getUserId())).toList();
            case "save", "saveAndFlush" -> {
                UserPresence p = (UserPresence) args[0];
                presenceRows.removeIf(x -> x.getUserId().equals(p.getUserId()));
                presenceRows.add(p);
                yield p;
            }
            default -> unexpected(m.getName());
        });

        UserNotificationRepository notificationRepo = fake(UserNotificationRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findForUser" -> page(notifications.stream().filter(n -> n.getUser().getId().equals(args[0])),
                    newestFirst(), (Pageable) args[1]);
            case "findUnreadForUser" -> page(notifications.stream()
                    .filter(n -> n.getUser().getId().equals(args[0]) && n.getReadAt() == null),
                    newestFirst(), (Pageable) args[1]);
            case "findMine" -> notifications.stream().filter(n -> n.getId().equals(args[0])
                    && n.getUser().getId().equals(args[1])).findFirst();
            case "findById" -> notifications.stream().filter(n -> n.getId().equals(args[0])).findFirst();
            case "findUnreadGroup" -> notifications.stream().filter(n -> n.getUser().getId().equals(args[0])
                    && Objects.equals(n.getGroupKey(), args[1]) && n.getReadAt() == null).findFirst();
            case "countUnread" -> notifications.stream()
                    .filter(n -> n.getUser().getId().equals(args[0]) && n.getReadAt() == null).count();
            case "countByUserAndTitle" -> notifications.stream()
                    .filter(n -> n.getUser().getId().equals(args[0]) && n.getTitle().equals(args[1])).count();
            case "markAllRead" -> {
                int n = 0;
                for (UserNotification x : notifications) {
                    if (x.getUser().getId().equals(args[0]) && x.getReadAt() == null) {
                        x.setReadAt((Instant) args[1]);
                        n++;
                    }
                }
                yield n;
            }
            case "markGroupRead" -> {
                int n = 0;
                for (UserNotification x : notifications) {
                    if (x.getUser().getId().equals(args[0]) && Objects.equals(x.getGroupKey(), args[1])
                            && x.getReadAt() == null) {
                        x.setReadAt((Instant) args[2]);
                        n++;
                    }
                }
                yield n;
            }
            case "save", "saveAndFlush" -> save(notifications, (UserNotification) args[0], UserNotification::getId,
                    UserNotification::setId);
            case "delete" -> notifications.remove(args[0]) ? null : null;
            default -> unexpected(m.getName());
        });

        gateway = new RealtimeGateway() {
            @Override
            public void toUser(Long userId, String queue, RealtimeEvent event) {
                pushes.add(new Pushed("user:" + userId, queue, event));
            }

            @Override
            public void toRoom(Long communityId, RealtimeEvent event) {
                pushes.add(new Pushed("room:" + communityId, RealtimeGateway.roomTopic(communityId), event));
            }

            @Override
            public void broadcastPresence(RealtimeEvent event) {
                pushes.add(new Pushed("presence", RealtimeGateway.TOPIC_PRESENCE, event));
            }
        };
        AppProperties props = new AppProperties("http://localhost:3000", BACKEND, "Asia/Dhaka", null,
                new AppProperties.Cloudinary("", "", "", "pettis/pets"), null, new AppProperties.Upload("./uploads"),
                null);
        presence = new PresenceService(presenceRepo, gateway, () -> now);
        notificationCenter = new NotificationCenter(notificationRepo, gateway, () -> now);
        realtime = new ChatRealtime(gateway, presence, notificationCenter, memberRepo);
        media = new ChatMediaService(props, new ChatUploadRateLimiter(() -> now));
        markers = new ChatReadMarkers(readRepo, roomRepo, () -> now);

        communityService = new CommunityService(communityRepo, memberRepo, threadRepo, this::tick);
        discussions = new DiscussionService(communityService, threadRepo, postRepo,
                new CommunityThreadRateLimiter(() -> now), this::tick);
        DirectMessageRateLimiter limiter = new DirectMessageRateLimiter(() -> now);
        messaging = new MessagingService(conversationRepo, messageRepo, blockRepo, userRepo, limiter, reactionRepo,
                media, realtime, this::tick);
        chat = new CommunityChatService(communityService, memberRepo, roomRepo, markers, reactionRepo, limiter, media,
                realtime, this::tick);
        CommunityActivityHub hub = new CommunityActivityHub(realtime, markers);
        communityService.setActivityListener(hub);
        discussions.setActivityListener(hub);
    }

    /** What the unread queries count: to the user, not read, not unsent, and not from someone the user blocked. */
    private boolean unreadFor(DirectMessage x, Long userId) {
        return !x.getSender().getId().equals(userId) && x.getReadAt() == null && x.getDeletedAt() == null
                && blocks.stream().noneMatch(b -> b.getBlocker().getId().equals(userId)
                        && b.getBlocked().getId().equals(x.getSender().getId()));
    }

    private Stream<CommunityChatMessage> inRoom(Long id) {
        return roomMessages.stream().filter(x -> x.getCommunity().getId().equals(id));
    }

    private static Comparator<UserNotification> newestFirst() {
        return Comparator.comparing(UserNotification::getCreatedAt).thenComparing(UserNotification::getId).reversed();
    }

    /** Pushes of one event type to one target ("user:1", "room:5", "presence"). */
    List<Pushed> pushed(String target, String type) {
        return pushes.stream().filter(p -> p.target().equals(target) && p.event().type().equals(type)).toList();
    }

    List<UserNotification> notificationsOf(User u) {
        return notifications.stream().filter(n -> n.getUser().getId().equals(u.getId())).toList();
    }

    Optional<CommunityChatMessage> roomMessage(Long id) {
        return roomMessages.stream().filter(x -> x.getId().equals(id)).findFirst();
    }

    // ---------- helpers for the fakes ----------

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) ->
                switch (m.getName()) {
                    case "toString" -> "Fake" + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> handler.invoke(proxy, m, args);
                });
    }

    private static Object unexpected(String name) {
        throw new AssertionError("Unexpected repository call: " + name);
    }

    private <T> T save(List<T> list, T item, Function<T, Long> getId, java.util.function.BiConsumer<T, Long> setId) {
        if (getId.apply(item) == null) {
            setId.accept(item, nextId++);
            list.add(item);
        }
        return item;
    }

    private static <T> PageImpl<T> page(Stream<T> s, Comparator<T> order, Pageable p) {
        List<T> all = s.sorted(order).toList();
        int from = (int) Math.min(p.getOffset(), all.size());
        int to = Math.min(from + p.getPageSize(), all.size());
        return new PageImpl<>(all.subList(from, to), p, all.size());
    }

    private static <T> List<T> limit(Stream<T> s, Pageable p) {
        return s.limit(p.getPageSize()).toList();
    }

    private static List<Object[]> counts(Stream<Long> ids) {
        Map<Long, Long> map = ids.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return map.entrySet().stream().map(e -> new Object[] {e.getKey(), e.getValue()}).toList();
    }

    private static boolean matches(Community c, String pattern) {
        String inner = pattern.replaceAll("^%|%$", "").replace("\\%", "%").replace("\\_", "_");
        return c.getName().toLowerCase().contains(inner)
                || (c.getDescription() != null && c.getDescription().toLowerCase().contains(inner));
    }

    private CommunityMember membership(Long communityId, Long userId) {
        return members.stream().filter(x -> x.getCommunity().getId().equals(communityId)
                && x.getUser().getId().equals(userId)).findFirst().orElse(null);
    }

    private Stream<DirectMessage> inConversation(Long id) {
        return messages.stream().filter(x -> x.getConversation().getId().equals(id));
    }

    private static boolean participant(DirectConversation c, Long userId) {
        return c.getUserA().getId().equals(userId) || c.getUserB().getId().equals(userId);
    }

    /** Every service call that reads the clock moves it on by one second, so ordering is deterministic. */
    private Instant tick() {
        now = now.plusSeconds(1);
        return now;
    }

    void advance(Duration d) {
        now = now.plus(d);
    }

    CommunityRole roleOf(Long communityId, User u) {
        CommunityMember m = membership(communityId, u.getId());
        return m == null ? null : m.getRole();
    }

    static User user(Long id, String fullName) {
        User u = new User();
        u.setId(id);
        u.setFullName(fullName);
        u.setEmail("user" + id + "@example.com");
        u.setPhone("0171100000" + id);
        u.setPasswordHash("$2a$10$secrethash" + id);
        u.setNtfyTopic("topic-" + id);
        return u;
    }
}
