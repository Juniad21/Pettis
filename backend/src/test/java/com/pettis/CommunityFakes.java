package com.pettis;

import com.pettis.model.Community;
import com.pettis.model.CommunityMember;
import com.pettis.model.CommunityPost;
import com.pettis.model.CommunityRole;
import com.pettis.model.CommunityThread;
import com.pettis.model.DirectConversation;
import com.pettis.model.DirectMessage;
import com.pettis.model.User;
import com.pettis.model.UserBlock;
import com.pettis.repository.CommunityMemberRepository;
import com.pettis.repository.CommunityPostRepository;
import com.pettis.repository.CommunityRepository;
import com.pettis.repository.CommunityThreadRepository;
import com.pettis.repository.CommunityUserRepository;
import com.pettis.repository.DirectConversationRepository;
import com.pettis.repository.DirectMessageRepository;
import com.pettis.repository.UserBlockRepository;
import com.pettis.service.CommunityService;
import com.pettis.service.CommunityThreadRateLimiter;
import com.pettis.service.DirectMessageRateLimiter;
import com.pettis.service.DiscussionService;
import com.pettis.service.MessagingService;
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
    private long nextId = 100;

    Instant now = Instant.parse("2026-12-06T10:00:00Z");

    final CommunityService communityService;
    final DiscussionService discussions;
    final MessagingService messaging;
    final CommunityUserRepository userRepo;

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
                            && !x.getSender().getId().equals(args[0]) && x.getReadAt() == null)
                    .map(x -> x.getConversation().getId()));
            case "countUnreadTotal" -> messages.stream()
                    .filter(x -> participant(x.getConversation(), (Long) args[0])
                            && !x.getSender().getId().equals(args[0]) && x.getReadAt() == null)
                    .count();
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

        communityService = new CommunityService(communityRepo, memberRepo, threadRepo, this::tick);
        discussions = new DiscussionService(communityService, threadRepo, postRepo,
                new CommunityThreadRateLimiter(() -> now), this::tick);
        messaging = new MessagingService(conversationRepo, messageRepo, blockRepo, userRepo,
                new DirectMessageRateLimiter(() -> now), this::tick);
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
