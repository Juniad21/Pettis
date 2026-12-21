// Likes, saves, comments and reports.
// Feature: Pet Posts.
package com.pettis.posts.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.PostRateLimiter;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.posts.dto.PetPostDtos.*;
import com.pettis.posts.exception.PostFieldException;
import com.pettis.posts.model.PetPost;
import com.pettis.posts.model.PostComment;
import com.pettis.posts.model.PostLike;
import com.pettis.posts.model.PostReport;
import com.pettis.posts.model.PostSave;
import com.pettis.posts.repository.PostCommentRepository;
import com.pettis.posts.repository.PostLikeRepository;
import com.pettis.posts.repository.PostReportRepository;
import com.pettis.posts.repository.PostSaveRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Likes, saves, comments and reports on pet posts (Module 2, Pronoy).
 * <ul>
 *   <li>Like and save are toggles. The author gets an ntfy notification the first time a user likes a post, and
 *       for every comment; never for their own actions. A failed notification never blocks the action.</li>
 *   <li>Comment authors edit or delete their own comments; the post author deletes any comment on the post.
 *       Deleting is soft ("[removed]"). Anyone else gets 404.</li>
 *   <li>One report per user per post, never on your own post. With {@link PostService#HIDE_AT_REPORTS} reports
 *       the post is hidden from everyone but its author.</li>
 *   <li>Hidden and deleted posts answer 404 to everyone except (for hidden ones) the author.</li>
 *   <li>At most 60 comments per user per hour (PostRateLimiter, 429).</li>
 * </ul>
 */
@Service
public class InteractionService {

    private static final Logger log = LoggerFactory.getLogger(InteractionService.class);

    public static final String REMOVED = "[removed]";
    public static final String COMMENT_NOT_FOUND = "Comment not found";
    public static final String OWN_POST = "You cannot report your own post";
    public static final String ALREADY_REPORTED = "You have already reported this post";
    public static final String REPORTED = "Thanks for letting us know. Posts reported by several people are hidden "
            + "while they are under review.";
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    private final PostService postService;
    private final PostLikeRepository likes;
    private final PostSaveRepository saves;
    private final PostCommentRepository comments;
    private final PostReportRepository reports;
    private final NotificationService notifications;
    private final AppProperties props;
    private final PostRateLimiter limiter;
    private final Supplier<Instant> clock;

    @Autowired
    public InteractionService(PostService postService, PostLikeRepository likes, PostSaveRepository saves,
                              PostCommentRepository comments, PostReportRepository reports,
                              NotificationService notifications, AppProperties props, PostRateLimiter limiter) {
        this(postService, likes, saves, comments, reports, notifications, props, limiter, Instant::now);
    }

    /** For tests. */
    public InteractionService(PostService postService, PostLikeRepository likes, PostSaveRepository saves,
                              PostCommentRepository comments, PostReportRepository reports,
                              NotificationService notifications, AppProperties props, PostRateLimiter limiter,
                              Supplier<Instant> clock) {
        this.postService = postService;
        this.likes = likes;
        this.saves = saves;
        this.comments = comments;
        this.reports = reports;
        this.notifications = notifications;
        this.props = props;
        this.limiter = limiter;
        this.clock = clock;
    }

    // ---------- likes and saves ----------

    @Transactional
    public LikeResult toggleLike(User user, Long postId) {
        PetPost p = postService.requireVisible(user, postId);
        PostLike like = likes.findOne(p.getId(), user.getId()).orElse(null);
        boolean liked;
        if (like != null) {
            like.setActive(!like.isActive());
            likes.saveAndFlush(like);
            liked = like.isActive();
        } else {
            PostLike l = new PostLike();
            l.setPost(p);
            l.setUser(user);
            l.setActive(true);
            l.setCreatedAt(clock.get());
            likes.saveAndFlush(l); // a parallel double click hits the unique key: 409 from PostExceptionHandler
            liked = true;
            notifyAuthor(p, user, "Pettis: new like", firstName(user) + " liked your post" + about(p) + ".",
                    "heart,paw_prints");
        }
        return new LikeResult(p.getId(), liked, likes.countActive(p.getId()));
    }

    @Transactional
    public SaveResult toggleSave(User user, Long postId) {
        PetPost p = postService.requireVisible(user, postId);
        PostSave existing = saves.findOne(p.getId(), user.getId()).orElse(null);
        if (existing != null) {
            saves.delete(existing);
            return new SaveResult(p.getId(), false);
        }
        PostSave s = new PostSave();
        s.setPost(p);
        s.setUser(user);
        s.setCreatedAt(clock.get());
        saves.saveAndFlush(s);
        return new SaveResult(p.getId(), true);
    }

    // ---------- comments ----------

    /** Comments oldest first; removed ones stay in place as "[removed]". */
    @Transactional(readOnly = true)
    public CommentPage listComments(User viewer, Long postId, Integer page, Integer size) {
        PetPost p = postService.requireVisible(viewer, postId);
        PageRequest pr = pageRequest(page, size);
        Page<PostComment> found = comments.findForPost(p.getId(), pr);
        List<CommentView> items = found.getContent().stream().map(c -> toView(c, p, viewer)).toList();
        return new CommentPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    @Transactional
    public CommentView addComment(User author, Long postId, CommentRequest req) {
        PetPost p = postService.requireVisible(author, postId);
        String body = requireBody(req);
        limiter.checkComment(author.getId()); // last, so a refused request never uses up the hourly quota
        PostComment c = new PostComment();
        c.setPost(p);
        c.setAuthor(author);
        c.setBody(body);
        c.setCreatedAt(clock.get());
        PostComment saved = comments.saveAndFlush(c);
        notifyAuthor(p, author, "Pettis: new comment",
                firstName(author) + " commented on your post" + about(p) + ": " + preview(body, 120),
                "speech_balloon,paw_prints");
        return toView(saved, p, author);
    }

    /** The comment's author only (others get 404), and not after it was removed. */
    @Transactional
    public CommentView editComment(User user, Long commentId, CommentRequest req) {
        PostComment c = requireComment(user, commentId);
        if (!PostService.sameUser(c.getAuthor(), user)) {
            throw ApiException.notFound(COMMENT_NOT_FOUND);
        }
        if (c.isDeleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "This comment was removed and cannot be edited");
        }
        c.setBody(requireBody(req));
        c.setEditedAt(clock.get());
        return toView(comments.saveAndFlush(c), c.getPost(), user);
    }

    /** Soft delete by the comment's author or the post's author (others get 404). Deleting twice is harmless. */
    @Transactional
    public CommentView deleteComment(User user, Long commentId) {
        PostComment c = requireComment(user, commentId);
        if (!canDelete(c, user)) {
            throw ApiException.notFound(COMMENT_NOT_FOUND);
        }
        if (!c.isDeleted()) {
            c.setDeleted(true);
            comments.saveAndFlush(c);
        }
        return toView(c, c.getPost(), user);
    }

    // ---------- reports ----------

    @Transactional
    public ReportResult report(User reporter, Long postId, ReportRequest req) {
        PetPost p = postService.requireVisible(reporter, postId);
        if (PostService.isAuthor(reporter, p)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, OWN_POST);
        }
        if (reports.hasReported(p.getId(), reporter.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_REPORTED);
        }
        String note = PostService.trimToNull(req.note());
        if (note != null && note.length() > 300) {
            throw new PostFieldException("note", "Note must be at most 300 characters");
        }
        PostReport r = new PostReport();
        r.setPost(p);
        r.setReporter(reporter);
        r.setReason(req.reason());
        r.setNote(note);
        r.setCreatedAt(clock.get());
        reports.saveAndFlush(r); // a parallel duplicate hits the unique key: 409 from PostExceptionHandler
        return new ReportResult(p.getId(), true, REPORTED);
    }

    // ---------- helpers ----------

    /** A comment whose post the user may still see (deleted or hidden posts make their comments 404 too). */
    private PostComment requireComment(User user, Long commentId) {
        PostComment c = comments.findDetail(commentId)
                .orElseThrow(() -> ApiException.notFound(COMMENT_NOT_FOUND));
        try {
            postService.requireVisible(user, c.getPost().getId());
        } catch (ApiException e) {
            throw ApiException.notFound(COMMENT_NOT_FOUND);
        }
        return c;
    }

    private static boolean canDelete(PostComment c, User user) {
        return PostService.sameUser(c.getAuthor(), user) || PostService.isAuthor(user, c.getPost());
    }

    private CommentView toView(PostComment c, PetPost post, User viewer) {
        boolean mine = PostService.sameUser(c.getAuthor(), viewer);
        if (c.isDeleted()) {
            return new CommentView(c.getId(), post.getId(), null, REMOVED, c.getCreatedAt(), null, true, mine,
                    false, false);
        }
        return new CommentView(c.getId(), post.getId(), PostService.authorRef(c.getAuthor()), c.getBody(),
                c.getCreatedAt(), c.getEditedAt(), false, mine, mine,
                mine || PostService.isAuthor(viewer, post));
    }

    private static String requireBody(CommentRequest req) {
        String body = req == null ? null : PostService.trimToNull(req.body());
        if (body == null) {
            throw new PostFieldException("body", "Write a comment first");
        }
        if (body.length() > 500) {
            throw new PostFieldException("body", "Comment must be at most 500 characters");
        }
        return body;
    }

    private static PageRequest pageRequest(Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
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

    /**
     * Tells the post's author through their private ntfy topic, the same way the SOS board does. Never for the
     * author's own actions. The message has a first name only, no email or phone. Failures are only logged.
     */
    private void notifyAuthor(PetPost p, User actor, String title, String message, String tags) {
        if (PostService.isAuthor(actor, p)) {
            return;
        }
        try {
            String topic = p.getAuthor().getNtfyTopic();
            if (topic == null || topic.isBlank()) {
                return;
            }
            String path = "/posts/" + p.getId();
            if (center != null) {
                User author = p.getAuthor();
                NotificationCenter.afterCommit(() -> center.alert(author, NotificationType.POST_ACTIVITY, title,
                        message, path, null, tags));
                return;
            }
            notifications.send(topic, title, message, PublicLinks.page(props, path), tags);
        } catch (Exception e) {
            log.warn("Pet post notification failed for post {}: {}", p.getId(), e.getMessage());
        }
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    private static String about(PetPost p) {
        return p.getPetName() == null ? "" : " about " + p.getPetName();
    }

    static String firstName(User u) {
        String name = u == null || u.getFullName() == null ? "" : u.getFullName().trim();
        if (name.isEmpty()) {
            return "Someone";
        }
        return name.split("\\s+")[0];
    }

    static String preview(String text, int n) {
        String one = text.replaceAll("\\s+", " ").trim();
        return one.length() <= n ? one : one.substring(0, n - 1).trim() + "…";
    }
}
