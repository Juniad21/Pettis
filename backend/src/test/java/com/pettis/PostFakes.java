package com.pettis;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.ratelimit.PostRateLimiter;
import com.pettis.notifications.external.NotificationService;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.posts.model.PetPost;
import com.pettis.posts.model.PostComment;
import com.pettis.posts.model.PostLike;
import com.pettis.posts.model.PostMedia;
import com.pettis.posts.model.PostReport;
import com.pettis.posts.model.PostSave;
import com.pettis.posts.repository.PetPostRepository;
import com.pettis.posts.repository.PostCommentRepository;
import com.pettis.posts.repository.PostLikeRepository;
import com.pettis.posts.repository.PostMediaRepository;
import com.pettis.posts.repository.PostReportRepository;
import com.pettis.posts.repository.PostSaveRepository;
import com.pettis.posts.service.InteractionService;
import com.pettis.posts.service.PostMediaService;
import com.pettis.posts.service.PostService;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * In-memory fakes for the Pet Posts unit tests (no Spring, no database, no network). Alice, Bob, Carol and Dave are
 * users with an email, a phone and a password hash, so tests can check those never leak. The fake repositories
 * answer the custom queries the way the JPQL does (unique keys included) and fail the test on any other call.
 * Notifications are recorded instead of sent. The clock is a field tests can move.
 */
final class PostFakes {

    static final String BACKEND = "http://localhost:8080";
    static final String CLOUD = "demo-cloud";

    final User alice = user(1L, "Alice Rahman");
    final User bob = user(2L, "Bob Karim");
    final User carol = user(3L, "Carol Das");
    final User dave = user(4L, "Dave Roy");
    final List<User> users = List.of(alice, bob, carol, dave);

    final List<Pet> pets = new ArrayList<>();
    final List<PetPost> posts = new ArrayList<>();
    final List<PostMedia> media = new ArrayList<>();
    final List<PostLike> likes = new ArrayList<>();
    final List<PostSave> saves = new ArrayList<>();
    final List<PostComment> comments = new ArrayList<>();
    final List<PostReport> reports = new ArrayList<>();
    final List<String[]> notifications = new ArrayList<>();
    boolean notificationsFail = false;
    private long nextId = 100;

    Instant now = Instant.parse("2026-12-07T10:00:00Z");

    final AppProperties props;
    final PostRateLimiter limiter;
    final PostMediaService mediaService;
    final PostService postService;
    final InteractionService interactions;

    PostFakes(Path uploadDir) {
        props = new AppProperties("http://localhost:3000", BACKEND, "Asia/Dhaka", null,
                new AppProperties.Cloudinary(CLOUD, null, null, "pettis/pets"),
                new AppProperties.Ntfy(false, "http://localhost:1"),
                new AppProperties.Upload(uploadDir == null ? "build-test-uploads" : uploadDir.toString()), null);

        PetPostRepository postRepo = fake(PetPostRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findFeed" -> page(posts.stream().filter(p -> feedMatches(p, (Long) args[0], (String) args[1],
                            (String) args[2], (String) args[3], (Boolean) args[4], (Boolean) args[5], (Long) args[6])),
                    Comparator.comparing(PetPost::getCreatedAt).thenComparing(PetPost::getId).reversed(),
                    (Pageable) args[7]);
            case "findActive" -> posts.stream().filter(p -> p.getId().equals(args[0]) && !p.isDeleted()).findFirst();
            case "save", "saveAndFlush" -> save(posts, (PetPost) args[0], PetPost::getId, PetPost::setId);
            default -> unexpected(m.getName());
        });

        PostMediaRepository mediaRepo = fake(PostMediaRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findForPosts" -> media.stream().filter(x -> ((Collection<?>) args[0]).contains(x.getPost().getId()))
                    .sorted(Comparator.comparing((PostMedia x) -> x.getPost().getId())
                            .thenComparing(PostMedia::getPosition).thenComparing(PostMedia::getId))
                    .toList();
            case "save", "saveAndFlush" -> save(media, (PostMedia) args[0], PostMedia::getId, PostMedia::setId);
            case "saveAll" -> {
                for (Object x : (Iterable<?>) args[0]) {
                    save(media, (PostMedia) x, PostMedia::getId, PostMedia::setId);
                }
                yield args[0];
            }
            case "deleteAll" -> {
                for (Object x : (Iterable<?>) args[0]) {
                    media.remove(x);
                }
                yield null;
            }
            default -> unexpected(m.getName());
        });

        PostLikeRepository likeRepo = fake(PostLikeRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findOne" -> likes.stream().filter(l -> l.getPost().getId().equals(args[0])
                    && l.getUser().getId().equals(args[1])).findFirst();
            case "countForPosts" -> likes.stream()
                    .filter(l -> l.isActive() && ((Collection<?>) args[0]).contains(l.getPost().getId()))
                    .collect(Collectors.groupingBy(l -> l.getPost().getId())).entrySet().stream()
                    .map(e -> new Object[] {e.getKey(), (long) e.getValue().size(),
                            e.getValue().stream().filter(l -> l.getUser().getId().equals(args[1])).count()})
                    .toList();
            case "countActive" -> likes.stream().filter(l -> l.isActive() && l.getPost().getId().equals(args[0])).count();
            case "save", "saveAndFlush" -> {
                PostLike l = (PostLike) args[0];
                if (l.getId() == null && likes.stream().anyMatch(x -> x.getPost() == l.getPost()
                        && x.getUser().getId().equals(l.getUser().getId()))) {
                    throw new DataIntegrityViolationException("uq_post_likes_post_user");
                }
                yield save(likes, l, PostLike::getId, PostLike::setId);
            }
            default -> unexpected(m.getName());
        });

        PostSaveRepository saveRepo = fake(PostSaveRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findOne" -> saves.stream().filter(s -> s.getPost().getId().equals(args[0])
                    && s.getUser().getId().equals(args[1])).findFirst();
            case "savedAmong" -> saves.stream().filter(s -> ((Collection<?>) args[0]).contains(s.getPost().getId())
                    && s.getUser().getId().equals(args[1])).map(s -> s.getPost().getId()).toList();
            case "delete" -> saves.remove(args[0]) ? null : null;
            case "save", "saveAndFlush" -> save(saves, (PostSave) args[0], PostSave::getId, PostSave::setId);
            default -> unexpected(m.getName());
        });

        PostCommentRepository commentRepo = fake(PostCommentRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findForPost" -> page(comments.stream().filter(c -> c.getPost().getId().equals(args[0])),
                    Comparator.comparing(PostComment::getCreatedAt).thenComparing(PostComment::getId),
                    (Pageable) args[1]);
            case "findDetail" -> comments.stream().filter(c -> c.getId().equals(args[0])).findFirst();
            case "countForPosts" -> counts(comments.stream()
                    .filter(c -> !c.isDeleted() && ((Collection<?>) args[0]).contains(c.getPost().getId()))
                    .map(c -> c.getPost().getId()));
            case "save", "saveAndFlush" -> save(comments, (PostComment) args[0], PostComment::getId,
                    PostComment::setId);
            default -> unexpected(m.getName());
        });

        PostReportRepository reportRepo = fake(PostReportRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "hasReported" -> reports.stream().anyMatch(r -> r.getPost().getId().equals(args[0])
                    && r.getReporter().getId().equals(args[1]));
            case "countForPost" -> reportCount((Long) args[0]);
            case "countForPosts" -> counts(reports.stream()
                    .filter(r -> ((Collection<?>) args[0]).contains(r.getPost().getId()))
                    .map(r -> r.getPost().getId()));
            case "reportedAmong" -> reports.stream().filter(r -> ((Collection<?>) args[0]).contains(r.getPost().getId())
                    && r.getReporter().getId().equals(args[1])).map(r -> r.getPost().getId()).toList();
            case "save", "saveAndFlush" -> {
                PostReport r = (PostReport) args[0];
                if (r.getId() == null && reports.stream().anyMatch(x -> x.getPost() == r.getPost()
                        && x.getReporter().getId().equals(r.getReporter().getId()))) {
                    throw new DataIntegrityViolationException("uq_post_reports_post_reporter");
                }
                yield save(reports, r, PostReport::getId, PostReport::setId);
            }
            default -> unexpected(m.getName());
        });

        PetRepository petRepo = fake(PetRepository.class, (proxy, m, args) -> switch (m.getName()) {
            case "findByIdAndOwner" -> pets.stream().filter(p -> p.getId().equals(args[0])
                    && p.getOwner().getId().equals(((User) args[1]).getId())).findFirst();
            default -> unexpected(m.getName());
        });

        NotificationService notifier = new NotificationService(props) {
            @Override
            public boolean send(String topic, String title, String message, String clickUrl, String tags) {
                if (notificationsFail) {
                    throw new IllegalStateException("ntfy is down");
                }
                notifications.add(new String[] {topic, title, message, clickUrl});
                return true;
            }
        };

        limiter = new PostRateLimiter(() -> now);
        mediaService = new PostMediaService(props, limiter);
        postService = new PostService(postRepo, mediaRepo, likeRepo, saveRepo, commentRepo, reportRepo, petRepo,
                mediaService, limiter, this::tick);
        interactions = new InteractionService(postService, likeRepo, saveRepo, commentRepo, reportRepo, notifier,
                props, limiter, this::tick);
    }

    // ---------- test data ----------

    Pet pet(User owner, String name, String species) {
        Pet p = new Pet();
        p.setId(nextId++);
        p.setOwner(owner);
        p.setName(name);
        p.setSpecies(species);
        p.setOwnerName(owner.getFullName());
        p.setOwnerPhone(owner.getPhone());
        p.setAgeYears(2);
        p.setTagCode("PET-" + p.getId());
        pets.add(p);
        return p;
    }

    static String localImage() {
        return BACKEND + "/uploads/" + java.util.UUID.randomUUID() + ".jpg";
    }

    static String localVideo() {
        return BACKEND + "/uploads/" + java.util.UUID.randomUUID() + ".mp4";
    }

    long reportCount(Long postId) {
        return reports.stream().filter(r -> r.getPost().getId().equals(postId)).count();
    }

    void advance(Duration d) {
        now = now.plus(d);
    }

    // ---------- the feed query, as the JPQL does it ----------

    private boolean feedMatches(PetPost p, Long viewerId, String species, String tagPattern, String text,
                                boolean mineOnly, boolean savedOnly, long hideAt) {
        if (p.isDeleted()) {
            return false;
        }
        if (!species.isEmpty() && (p.getSpecies() == null || !p.getSpecies().toLowerCase().equals(species))) {
            return false;
        }
        if (!"%".equals(tagPattern)) {
            String tag = tagPattern.substring(1, tagPattern.length() - 1); // ",dog,"
            if (p.getTags() == null || !("," + p.getTags() + ",").contains(tag)) {
                return false;
            }
        }
        if (!"%".equals(text)) {
            String inner = text.substring(1, text.length() - 1).replace("\\%", "%").replace("\\_", "_")
                    .replace("\\\\", "\\");
            boolean hit = p.getCaption().toLowerCase().contains(inner)
                    || (p.getPetName() != null && p.getPetName().toLowerCase().contains(inner));
            if (!hit) {
                return false;
            }
        }
        boolean mine = p.getAuthor().getId().equals(viewerId);
        if (mineOnly && !mine) {
            return false;
        }
        if (savedOnly && saves.stream().noneMatch(s -> s.getPost() == p && s.getUser().getId().equals(viewerId))) {
            return false;
        }
        return mine || reportCount(p.getId()) < hideAt;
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

    private <T> T save(List<T> list, T item, Function<T, Long> getId, BiConsumer<T, Long> setId) {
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

    private static List<Object[]> counts(Stream<Long> ids) {
        Map<Long, Long> map = ids.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return map.entrySet().stream().map(e -> new Object[] {e.getKey(), e.getValue()}).toList();
    }

    /** Every service call that reads the clock moves it on by one second, so ordering is deterministic. */
    private Instant tick() {
        now = now.plusSeconds(1);
        return now;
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
