// Threads and replies inside a community.
// Feature: Communities.
package com.pettis.communities.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.CommunityThreadRateLimiter;
import com.pettis.communities.dto.CommunityDtos.*;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.repository.CommunityPostRepository;
import com.pettis.communities.repository.CommunityThreadRepository;
import static com.pettis.communities.service.CommunitySupport.countMap;
import static com.pettis.communities.service.CommunitySupport.preview;
import static com.pettis.communities.service.CommunitySupport.sameUser;
import static com.pettis.communities.service.CommunitySupport.trimToNull;
import static com.pettis.communities.service.CommunitySupport.userRef;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Group discussions inside a community (Module 2, Mashia).
 * <ul>
 *   <li>Anyone logged in can read; only members can start threads, reply and edit.</li>
 *   <li>Authors edit or delete their own replies; OWNER and MODERATOR delete any reply in their community.</li>
 *   <li>Deleting is soft: the reply stays in place as "[removed]".</li>
 *   <li>OWNER and MODERATOR pin and lock threads. A locked thread takes no new replies or edits.</li>
 *   <li>At most 5 new threads per user per hour (CommunityThreadRateLimiter, 429).</li>
 * </ul>
 */
@Service
public class DiscussionService {

    public static final String THREAD_NOT_FOUND = "Discussion not found";
    public static final String POST_NOT_FOUND = "Reply not found";
    public static final String LOCKED = "This discussion is locked. New replies are turned off.";
    public static final int EXCERPT_LENGTH = 160;

    private final CommunityService communityService;
    private final CommunityThreadRepository threads;
    private final CommunityPostRepository posts;
    private final CommunityThreadRateLimiter limiter;
    private final Supplier<Instant> clock;
    private CommunityActivityListener activity = new CommunityActivityListener() {};

    @Autowired
    public DiscussionService(CommunityService communityService, CommunityThreadRepository threads,
                             CommunityPostRepository posts, CommunityThreadRateLimiter limiter) {
        this(communityService, threads, posts, limiter, Instant::now);
    }

    /** For tests. */
    public DiscussionService(CommunityService communityService, CommunityThreadRepository threads,
                             CommunityPostRepository posts, CommunityThreadRateLimiter limiter,
                             Supplier<Instant> clock) {
        this.communityService = communityService;
        this.threads = threads;
        this.posts = posts;
        this.limiter = limiter;
        this.clock = clock;
    }

    /** Optional hook for the notification bar (see CommunityActivityHub). */
    public void setActivityListener(CommunityActivityListener listener) {
        this.activity = listener == null ? new CommunityActivityListener() {} : listener;
    }

    // ---------- threads ----------

    /** Threads of a community: pinned first, then the most recently active. */
    @Transactional(readOnly = true)
    public ThreadPage listThreads(User viewer, Long communityId, Integer page, Integer size) {
        Community c = communityService.require(communityId);
        PageRequest pr = CommunitySupport.pageRequest(page, size, null);
        Page<CommunityThread> found = threads.findForCommunity(c.getId(), pr);
        Map<Long, Long> replies = replyCounts(found.getContent());
        List<ThreadSummary> items = found.getContent().stream()
                .map(t -> toSummary(t, replies.getOrDefault(t.getId(), 0L))).toList();
        return new ThreadPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    /** Members only. */
    @Transactional
    public ThreadSummary createThread(User author, Long communityId, CreateThreadRequest req) {
        Community c = communityService.require(communityId);
        if (communityService.roleOf(c.getId(), author).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Join this community to start a discussion");
        }
        String title = CommunitySupport.clean(req.title());
        String body = trimToNull(req.body());
        if (title == null || title.length() < 3) {
            throw new CommunityFieldException("title", "Title must be between 3 and 120 characters");
        }
        if (body == null) {
            throw new CommunityFieldException("body", "Write something to start the discussion");
        }
        limiter.check(author.getId()); // last, so a refused request never uses up the hourly quota

        Instant now = clock.get();
        CommunityThread t = new CommunityThread();
        t.setCommunity(c);
        t.setAuthor(author);
        t.setTitle(title);
        t.setBody(body);
        t.setCreatedAt(now);
        t.setLastActivityAt(now);
        return toSummary(threads.saveAndFlush(t), 0);
    }

    /** The opening post, the viewer's permissions and one page of replies (oldest first). */
    @Transactional(readOnly = true)
    public ThreadDetail getThread(User viewer, Long threadId, Integer page, Integer size) {
        CommunityThread t = requireThread(threadId);
        CommunityRole role = communityService.roleOf(t.getCommunity().getId(), viewer).orElse(null);
        PageRequest pr = CommunitySupport.pageRequest(page, size, null);
        Page<CommunityPost> found = posts.findForThread(t.getId(), pr);
        List<PostView> items = found.getContent().stream().map(p -> toPostView(p, viewer, role, t)).toList();
        PostPage replies = new PostPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
        Community c = t.getCommunity();
        return new ThreadDetail(t.getId(), new CommunityRef(c.getId(), c.getName(), c.getSlug(), c.getTopic()),
                t.getTitle(), t.getBody(), userRef(t.getAuthor()), t.isPinned(), t.isLocked(), replyCount(t),
                t.getCreatedAt(), t.getLastActivityAt(), role, role != null && !t.isLocked(),
                role != null && role.canModerate(), replies);
    }

    /** OWNER or MODERATOR only. */
    @Transactional
    public ThreadSummary pin(User user, Long threadId, PinRequest req) {
        CommunityThread t = requireModerator(user, threadId, "Only the owner or a moderator can pin discussions");
        t.setPinned(Boolean.TRUE.equals(req.pinned()));
        return toSummary(threads.saveAndFlush(t), replyCount(t));
    }

    /** OWNER or MODERATOR only. */
    @Transactional
    public ThreadSummary lock(User user, Long threadId, LockRequest req) {
        CommunityThread t = requireModerator(user, threadId, "Only the owner or a moderator can lock discussions");
        t.setLocked(Boolean.TRUE.equals(req.locked()));
        return toSummary(threads.saveAndFlush(t), replyCount(t));
    }

    // ---------- replies ----------

    /** Members only, and not in a locked thread. */
    @Transactional
    public PostView reply(User author, Long threadId, PostRequest req) {
        CommunityThread t = requireThread(threadId);
        CommunityRole role = communityService.roleOf(t.getCommunity().getId(), author)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Join this community to reply"));
        if (t.isLocked()) {
            throw new ApiException(HttpStatus.CONFLICT, LOCKED);
        }
        String body = requireBody(req);
        Instant now = clock.get();
        CommunityPost p = new CommunityPost();
        p.setThread(t);
        p.setAuthor(author);
        p.setBody(body);
        p.setCreatedAt(now);
        CommunityPost saved = posts.saveAndFlush(p);
        t.setLastActivityAt(now);
        threads.saveAndFlush(t);
        try {
            activity.replyPosted(t, saved, author);
        } catch (RuntimeException e) {
            // a notification problem never blocks a reply
        }
        return toPostView(saved, author, role, t);
    }

    /** The author only, while still a member, not after removal and not in a locked thread. */
    @Transactional
    public PostView edit(User user, Long postId, PostRequest req) {
        CommunityPost p = requirePost(postId);
        CommunityThread t = p.getThread();
        if (!sameUser(p.getAuthor(), user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only edit your own replies");
        }
        CommunityRole role = communityService.roleOf(t.getCommunity().getId(), user)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Join this community to edit your replies"));
        if (p.isDeleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "This reply was removed and cannot be edited");
        }
        if (t.isLocked()) {
            throw new ApiException(HttpStatus.CONFLICT, LOCKED);
        }
        p.setBody(requireBody(req));
        p.setEditedAt(clock.get());
        return toPostView(posts.saveAndFlush(p), user, role, t);
    }

    /** Soft delete: the author, or the community's OWNER or a MODERATOR. Deleting twice is harmless. */
    @Transactional
    public PostView delete(User user, Long postId) {
        CommunityPost p = requirePost(postId);
        CommunityThread t = p.getThread();
        CommunityRole role = communityService.roleOf(t.getCommunity().getId(), user).orElse(null);
        boolean moderator = role != null && role.canModerate();
        if (!sameUser(p.getAuthor(), user) && !moderator) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only delete your own replies");
        }
        if (!p.isDeleted()) {
            p.setDeleted(true);
            p = posts.saveAndFlush(p);
        }
        return toPostView(p, user, role, t);
    }

    // ---------- helpers ----------

    private CommunityThread requireThread(Long id) {
        return threads.findDetail(id).orElseThrow(() -> ApiException.notFound(THREAD_NOT_FOUND));
    }

    private CommunityPost requirePost(Long id) {
        return posts.findDetail(id).orElseThrow(() -> ApiException.notFound(POST_NOT_FOUND));
    }

    // ===== IMPORTANT: role check, only owners and moderators of the community =====
    private CommunityThread requireModerator(User user, Long threadId, String message) {
        CommunityThread t = requireThread(threadId);
        boolean ok = communityService.roleOf(t.getCommunity().getId(), user)
                .map(CommunityRole::canModerate).orElse(false);
        if (!ok) {
            throw new ApiException(HttpStatus.FORBIDDEN, message);
        }
        return t;
    }

    private static String requireBody(PostRequest req) {
        String body = trimToNull(req.body());
        if (body == null) {
            throw new CommunityFieldException("body", "Reply cannot be empty");
        }
        return body;
    }

    private Map<Long, Long> replyCounts(List<CommunityThread> list) {
        if (list.isEmpty()) {
            return Map.of();
        }
        return countMap(posts.countRepliesByThreadIds(list.stream().map(CommunityThread::getId).toList()));
    }

    private long replyCount(CommunityThread t) {
        return replyCounts(List.of(t)).getOrDefault(t.getId(), 0L);
    }

    private static ThreadSummary toSummary(CommunityThread t, long replyCount) {
        return new ThreadSummary(t.getId(), t.getCommunity().getId(), t.getTitle(),
                preview(t.getBody(), EXCERPT_LENGTH), userRef(t.getAuthor()), t.isPinned(), t.isLocked(), replyCount,
                t.getCreatedAt(), t.getLastActivityAt());
    }

    /** A removed reply keeps its place but shows "[removed]" with no author and no actions. */
    static PostView toPostView(CommunityPost p, User viewer, CommunityRole viewerRole, CommunityThread t) {
        boolean mine = sameUser(p.getAuthor(), viewer);
        if (p.isDeleted()) {
            return new PostView(p.getId(), t.getId(), null, CommunitySupport.REMOVED, p.getCreatedAt(), null,
                    true, mine, false, false);
        }
        boolean member = viewerRole != null;
        boolean canEdit = mine && member && !t.isLocked();
        boolean canDelete = mine || (viewerRole != null && viewerRole.canModerate());
        return new PostView(p.getId(), t.getId(), userRef(p.getAuthor()), p.getBody(), p.getCreatedAt(),
                p.getEditedAt(), false, mine, canEdit, canDelete);
    }
}
