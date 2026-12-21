// Pet posts; only the author can change them.
// Feature: Pet Posts.
package com.pettis.posts.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.PostRateLimiter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.posts.dto.PetPostDtos.*;
import com.pettis.posts.exception.PostFieldException;
import com.pettis.posts.model.PetPost;
import com.pettis.posts.model.PostMedia;
import com.pettis.posts.model.PostMediaType;
import com.pettis.posts.model.PostVisibility;
import com.pettis.posts.repository.PetPostRepository;
import com.pettis.posts.repository.PostCommentRepository;
import com.pettis.posts.repository.PostLikeRepository;
import com.pettis.posts.repository.PostMediaRepository;
import com.pettis.posts.repository.PostReportRepository;
import com.pettis.posts.repository.PostSaveRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pet Posts (Module 2, Pronoy): owners share photos, videos and a caption about their pets.
 * <ul>
 *   <li>Every logged-in user sees the feed. Only the author edits or deletes a post (others get 404).</li>
 *   <li>At most 6 media per post, at most 1 of them a video. A post without media needs a caption of 10+ characters.</li>
 *   <li>The optional pet must be one of the author's own pets; its name and species are copied onto the post.</li>
 *   <li>Deleting is soft. A post with {@link #HIDE_AT_REPORTS} or more reports is hidden from everyone but its
 *       author, who sees it marked "Under review" (filtered in the queries, nothing is deleted).</li>
 *   <li>Counts (likes, comments, reports) are always counted with grouped queries, one per page of posts.</li>
 *   <li>At most 10 new posts per user per hour (PostRateLimiter, 429).</li>
 * </ul>
 */
@Service
public class PostService {

    public static final String NOT_FOUND = "Post not found";
    public static final int HIDE_AT_REPORTS = 3;
    public static final int MAX_MEDIA = 6;
    public static final int MAX_VIDEOS = 1;
    public static final int MAX_TAGS = 5;
    public static final int MAX_TAG_LENGTH = 24;
    public static final int MIN_CAPTION_WITHOUT_MEDIA = 10;
    public static final int DEFAULT_PAGE_SIZE = 12;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_SEARCH = 100;

    public static final String CAPTION_TOO_SHORT = "Add a photo or video, or write a caption of at least "
            + MIN_CAPTION_WITHOUT_MEDIA + " characters";
    public static final String TOO_MANY_MEDIA = "A post can have at most " + MAX_MEDIA + " photos or videos";
    public static final String TOO_MANY_VIDEOS = "A post can have at most " + MAX_VIDEOS + " video";
    public static final String NOT_YOUR_PET = "Choose one of your own pets";
    public static final String BAD_TAG = "Tags can use letters, numbers and dashes (up to " + MAX_TAG_LENGTH
            + " characters each)";
    public static final String TOO_MANY_TAGS = "Use at most " + MAX_TAGS + " tags";

    private static final Pattern TAG = Pattern.compile("[a-z0-9][a-z0-9-]{0," + (MAX_TAG_LENGTH - 1) + "}");

    private final PetPostRepository posts;
    private final PostMediaRepository media;
    private final PostLikeRepository likes;
    private final PostSaveRepository saves;
    private final PostCommentRepository comments;
    private final PostReportRepository reports;
    private final PetRepository pets;
    private final PostMediaService mediaService;
    private final PostRateLimiter limiter;
    private final Supplier<Instant> clock;

    @Autowired
    public PostService(PetPostRepository posts, PostMediaRepository media, PostLikeRepository likes,
                       PostSaveRepository saves, PostCommentRepository comments, PostReportRepository reports,
                       PetRepository pets, PostMediaService mediaService, PostRateLimiter limiter) {
        this(posts, media, likes, saves, comments, reports, pets, mediaService, limiter, Instant::now);
    }

    /** For tests. */
    public PostService(PetPostRepository posts, PostMediaRepository media, PostLikeRepository likes,
                       PostSaveRepository saves, PostCommentRepository comments, PostReportRepository reports,
                       PetRepository pets, PostMediaService mediaService, PostRateLimiter limiter,
                       Supplier<Instant> clock) {
        this.posts = posts;
        this.media = media;
        this.likes = likes;
        this.saves = saves;
        this.comments = comments;
        this.reports = reports;
        this.pets = pets;
        this.mediaService = mediaService;
        this.limiter = limiter;
        this.clock = clock;
    }

    // ---------- lists ----------

    /** The feed, newest first, with optional filters. Hidden posts only appear for their author. */
    @Transactional(readOnly = true)
    public PostPage feed(User viewer, String species, String tag, String q, boolean mineOnly, boolean savedOnly,
                         Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        String speciesFilter = species == null ? "" : species.trim().toLowerCase(Locale.ROOT);
        if (speciesFilter.length() > 40) {
            problems.put("species", "Species must be at most 40 characters");
        }
        String tagFilter = tag == null || tag.isBlank() ? null : normaliseTag(tag);
        if (tag != null && !tag.isBlank() && tagFilter == null) {
            problems.put("tag", BAD_TAG);
        }
        if (q != null && q.length() > MAX_SEARCH) {
            problems.put("q", "Search must be at most " + MAX_SEARCH + " characters");
        }
        PageRequest pr = pageRequest(page, size, problems);
        Page<PetPost> found = posts.findFeed(viewer.getId(), speciesFilter,
                tagFilter == null ? "%" : "%," + tagFilter + ",%", likePattern(q), mineOnly, savedOnly,
                HIDE_AT_REPORTS, pr);
        return new PostPage(views(viewer, found.getContent()), pr.getPageNumber(), pr.getPageSize(),
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PostPage mine(User viewer, Integer page, Integer size) {
        return feed(viewer, null, null, null, true, false, page, size);
    }

    @Transactional(readOnly = true)
    public PostPage saved(User viewer, Integer page, Integer size) {
        return feed(viewer, null, null, null, false, true, page, size);
    }

    @Transactional(readOnly = true)
    public PostView get(User viewer, Long id) {
        return view(viewer, requireVisible(viewer, id));
    }

    // ---------- create, update, delete ----------

    @Transactional
    public PostView create(User author, CreatePostRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        String caption = trimToNull(req.caption());
        List<String> tags = normaliseTags(req.tags(), problems);
        List<MediaInput> items = req.media() == null ? List.of() : req.media();
        checkMedia(items, problems);
        checkCaption(caption, items.size(), problems);

        Pet pet = null;
        if (req.petId() != null) {
            pet = pets.findByIdAndOwner(req.petId(), author).orElse(null);
            if (pet == null) {
                problems.put("petId", NOT_YOUR_PET);
            }
        }
        if (!problems.isEmpty()) {
            throw new PostFieldException(HttpStatus.BAD_REQUEST, problems);
        }
        limiter.checkPost(author.getId()); // last, so a refused request never uses up the hourly quota

        Instant now = clock.get();
        PetPost p = new PetPost();
        p.setAuthor(author);
        p.setCaption(caption);
        p.setTags(joinTags(tags));
        p.setVisibility(PostVisibility.PUBLIC);
        p.setCreatedAt(now);
        if (pet != null) {
            p.setPet(pet);
            p.setPetName(pet.getName());
            p.setSpecies(pet.getSpecies());
        } else {
            p.setPetName(trimToNull(req.petName()));
            p.setSpecies(trimToNull(req.species()));
        }
        PetPost saved = posts.saveAndFlush(p);
        for (int i = 0; i < items.size(); i++) {
            media.save(newMedia(saved, items.get(i), i, now));
        }
        return view(author, saved);
    }

    /** The author only (others get 404). Caption and tags always; media only when the list is sent. */
    @Transactional
    public PostView update(User user, Long id, UpdatePostRequest req) {
        PetPost p = requireOwn(user, id);
        Map<String, String> problems = new LinkedHashMap<>();
        String caption = trimToNull(req.caption());
        List<String> tags = normaliseTags(req.tags(), problems);

        List<PostMedia> current = media.findForPosts(List.of(p.getId()));
        int mediaCount = current.size();
        if (req.media() != null) {
            Set<Long> currentIds = new HashSet<>();
            current.forEach(m -> currentIds.add(m.getId()));
            for (MediaInput m : req.media()) {
                if (m.id() != null && !currentIds.contains(m.id())) {
                    problems.putIfAbsent("media", "One of the photos or videos does not belong to this post");
                }
            }
            checkMedia(req.media().stream().filter(m -> m.id() == null).toList(), problems);
            long videos = req.media().stream().filter(m -> m.type() == PostMediaType.VIDEO).count();
            if (req.media().size() > MAX_MEDIA) {
                problems.putIfAbsent("media", TOO_MANY_MEDIA);
            } else if (videos > MAX_VIDEOS) {
                problems.putIfAbsent("media", TOO_MANY_VIDEOS);
            }
            mediaCount = req.media().size();
        }
        checkCaption(caption, mediaCount, problems);
        if (!problems.isEmpty()) {
            throw new PostFieldException(HttpStatus.BAD_REQUEST, problems);
        }

        Instant now = clock.get();
        p.setCaption(caption);
        p.setTags(joinTags(tags));
        p.setUpdatedAt(now);
        PetPost saved = posts.saveAndFlush(p);

        if (req.media() != null) {
            Map<Long, PostMedia> byId = new HashMap<>();
            current.forEach(m -> byId.put(m.getId(), m));
            Set<Long> kept = new HashSet<>();
            List<PostMedia> toSave = new ArrayList<>();
            for (int i = 0; i < req.media().size(); i++) {
                MediaInput in = req.media().get(i);
                if (in.id() != null) {
                    PostMedia existing = byId.get(in.id());
                    existing.setPosition(i);
                    kept.add(existing.getId());
                    toSave.add(existing);
                } else {
                    toSave.add(newMedia(saved, in, i, now));
                }
            }
            // Removed items lose their row. The stored file is left alone: uploads are not tied to an owner, so a
            // URL could be shared and deleting the file could break someone else's post.
            List<PostMedia> removed = current.stream().filter(m -> !kept.contains(m.getId())).toList();
            if (!removed.isEmpty()) {
                media.deleteAll(removed);
            }
            media.saveAll(toSave);
        }
        return view(user, saved);
    }

    /** Soft delete; the author only (others get 404). */
    @Transactional
    public void delete(User user, Long id) {
        PetPost p = requireOwn(user, id);
        p.setDeleted(true);
        p.setUpdatedAt(clock.get());
        posts.saveAndFlush(p);
    }

    // ---------- lookups shared with InteractionService ----------

    // ===== IMPORTANT: posts with many reports are hidden from everyone but the author =====
    /** A post the viewer may see: not deleted, and not hidden by reports unless the viewer wrote it. Else 404. */
    public PetPost requireVisible(User viewer, Long id) {
        PetPost p = posts.findActive(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isAuthor(viewer, p) && reports.countForPost(p.getId()) >= HIDE_AT_REPORTS) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return p;
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    /** A post the user wrote and that is not deleted. Anyone else gets 404. */
    public PetPost requireOwn(User user, Long id) {
        PetPost p = posts.findActive(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isAuthor(user, p)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return p;
    }

    public static boolean isAuthor(User user, PetPost p) {
        return sameUser(user, p.getAuthor());
    }

    /** Users are compared by id (the principal and the fetched entity are different objects). */
    public static boolean sameUser(User a, User b) {
        return a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }

    /** The only way a user leaves this feature: id and display name. Null for a deleted account. */
    public static AuthorRef authorRef(User u) {
        return u == null ? null : new AuthorRef(u.getId(), u.getFullName());
    }

    // ---------- views (no N+1: one grouped query per kind for the whole page) ----------

    public PostView view(User viewer, PetPost p) {
        return views(viewer, List.of(p)).get(0);
    }

    public List<PostView> views(User viewer, List<PetPost> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Long> ids = page.stream().map(PetPost::getId).toList();
        Map<Long, List<MediaView>> mediaByPost = new HashMap<>();
        for (PostMedia m : media.findForPosts(ids)) {
            mediaByPost.computeIfAbsent(m.getPost().getId(), k -> new ArrayList<>())
                    .add(new MediaView(m.getId(), m.getType(), UploadUrls.current(m.getUrl()), m.getPosition()));
        }
        Map<Long, Long> likeCounts = new HashMap<>();
        Set<Long> likedByMe = new HashSet<>();
        for (Object[] r : likes.countForPosts(ids, viewer.getId())) {
            Long postId = (Long) r[0];
            likeCounts.put(postId, ((Number) r[1]).longValue());
            if (r[2] != null && ((Number) r[2]).longValue() > 0) {
                likedByMe.add(postId);
            }
        }
        Map<Long, Long> commentCounts = countMap(comments.countForPosts(ids));
        Map<Long, Long> reportCounts = countMap(reports.countForPosts(ids));
        Set<Long> savedByMe = new HashSet<>(saves.savedAmong(ids, viewer.getId()));
        Set<Long> reportedByMe = new HashSet<>(reports.reportedAmong(ids, viewer.getId()));

        return page.stream().map(p -> {
            boolean mine = isAuthor(viewer, p);
            List<MediaView> items = mediaByPost.getOrDefault(p.getId(), List.of()).stream()
                    .sorted((a, b) -> a.position() != b.position() ? Integer.compare(a.position(), b.position())
                            : Long.compare(a.id(), b.id()))
                    .toList();
            return new PostView(p.getId(), authorRef(p.getAuthor()), p.getCaption(),
                    p.getPet() == null ? null : p.getPet().getId(), p.getPetName(), p.getSpecies(),
                    splitTags(p.getTags()), items, likeCounts.getOrDefault(p.getId(), 0L),
                    commentCounts.getOrDefault(p.getId(), 0L), likedByMe.contains(p.getId()),
                    savedByMe.contains(p.getId()), reportedByMe.contains(p.getId()), mine,
                    mine && reportCounts.getOrDefault(p.getId(), 0L) >= HIDE_AT_REPORTS,
                    p.getCreatedAt(), p.getUpdatedAt());
        }).toList();
    }

    // ---------- validation helpers (pure, unit tested) ----------

    /** "#Dog Walk " -> null (space), "#Puppy" -> "puppy". Null when the tag is not allowed. */
    public static String normaliseTag(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim().toLowerCase(Locale.ROOT);
        while (t.startsWith("#")) {
            t = t.substring(1);
        }
        return TAG.matcher(t).matches() ? t : null;
    }

    /** Lowercase, without "#", without duplicates, in the given order. Problems go under "tags". */
    public static List<String> normaliseTags(List<String> raw, Map<String, String> problems) {
        if (raw == null) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String r : raw) {
            if (r == null || r.isBlank()) {
                continue;
            }
            String t = normaliseTag(r);
            if (t == null) {
                problems.putIfAbsent("tags", BAD_TAG);
            } else {
                out.add(t);
            }
        }
        if (out.size() > MAX_TAGS) {
            problems.putIfAbsent("tags", TOO_MANY_TAGS);
        }
        return List.copyOf(out);
    }

    /** New media only: count, one video at most, and every URL must be a file this server stored. */
    private void checkMedia(List<MediaInput> items, Map<String, String> problems) {
        if (items.size() > MAX_MEDIA) {
            problems.putIfAbsent("media", TOO_MANY_MEDIA);
            return;
        }
        if (items.stream().filter(m -> m.type() == PostMediaType.VIDEO).count() > MAX_VIDEOS) {
            problems.putIfAbsent("media", TOO_MANY_VIDEOS);
            return;
        }
        for (MediaInput m : items) {
            if (m.type() == null || m.url() == null) {
                problems.putIfAbsent("media", "Each photo or video needs a type and a URL");
                return;
            }
            try {
                mediaService.checkStoredUrl(m, "media");
            } catch (PostFieldException e) {
                problems.putIfAbsent("media", e.getMessage());
                return;
            }
        }
    }

    private static void checkCaption(String caption, int mediaCount, Map<String, String> problems) {
        if (caption == null) {
            problems.putIfAbsent("caption", "Caption is required");
        } else if (caption.length() > 2000) {
            problems.putIfAbsent("caption", "Caption must be at most 2000 characters");
        } else if (mediaCount == 0 && caption.length() < MIN_CAPTION_WITHOUT_MEDIA) {
            problems.putIfAbsent("caption", CAPTION_TOO_SHORT);
        }
    }

    private static PostMedia newMedia(PetPost post, MediaInput in, int position, Instant now) {
        PostMedia m = new PostMedia();
        m.setPost(post);
        m.setType(in.type());
        m.setUrl(in.url().trim());
        m.setPublicId(trimToNull(in.publicId()));
        m.setPosition(position);
        m.setCreatedAt(now);
        return m;
    }

    static String joinTags(List<String> tags) {
        return tags == null || tags.isEmpty() ? null : String.join(",", tags);
    }

    static List<String> splitTags(String tags) {
        return tags == null || tags.isBlank() ? List.of() : List.of(tags.split(","));
    }

    /** "%text%" in lower case with LIKE wildcards escaped, or "%" for no filter. */
    static String likePattern(String q) {
        if (q == null || q.isBlank()) {
            return "%";
        }
        String escaped = q.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    static PageRequest pageRequest(Integer page, Integer size, Map<String, String> problems) {
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_PAGE_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_PAGE_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!problems.isEmpty()) {
            throw new PostFieldException(HttpStatus.BAD_REQUEST, problems);
        }
        return PageRequest.of(p, n);
    }

    static Map<Long, Long> countMap(Collection<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] r : rows) {
            map.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return map;
    }

    static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
