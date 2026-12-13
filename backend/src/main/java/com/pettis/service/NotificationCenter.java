package com.pettis.service;

import com.pettis.dto.ChatDtos.RealtimeEvent;
import com.pettis.dto.NotificationDtos.*;
import com.pettis.exception.ApiException;
import com.pettis.exception.CommunityFieldException;
import com.pettis.model.NotificationType;
import com.pettis.model.User;
import com.pettis.model.UserNotification;
import com.pettis.repository.UserNotificationRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The in-app notification bar (bell). Each new or updated notification is pushed live to
 * /user/queue/notifications. Grouped notifications ("room:5", "dm:12") are aggregated: while one is unread, new
 * messages bump its count and text ("5 new messages in Dog Lovers Bangladesh") instead of adding rows. Opening the
 * chat marks the group read. Not related to the ntfy push service (NotificationService).
 */
@Service
public class NotificationCenter {

    public static final String NOT_FOUND = "Notification not found";
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private final UserNotificationRepository repo;
    private final RealtimeGateway gateway;
    private final Supplier<Instant> clock;

    @Autowired
    public NotificationCenter(UserNotificationRepository repo, RealtimeGateway gateway) {
        this(repo, gateway, Instant::now);
    }

    /** For tests. */
    public NotificationCenter(UserNotificationRepository repo, RealtimeGateway gateway, Supplier<Instant> clock) {
        this.repo = repo;
        this.gateway = gateway;
        this.clock = clock;
    }

    // ---------- creating ----------

    /**
     * A single notification (replies, mentions, new members, system messages). REQUIRES_NEW: it is usually created
     * after a chat message committed (see ChatRealtime), in its own short transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationView notify(User user, NotificationType type, String title, String body, String link) {
        UserNotification n = new UserNotification();
        n.setUser(user);
        n.setType(type);
        n.setTitle(clip(title, 120));
        n.setBody(body == null ? null : clip(body, 300));
        n.setLink(link);
        n.setCount(1);
        n.setCreatedAt(clock.get());
        return push(user.getId(), repo.save(n));
    }

    /**
     * Adds to the user's unread notification of the group, or starts one. title gets the new count, so the text
     * always matches ("1 new message" then "2 new messages").
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationView notifyGrouped(User user, NotificationType type, String groupKey, IntFunction<String> title,
                                          String body, String link) {
        UserNotification n = repo.findUnreadGroup(user.getId(), groupKey).orElse(null);
        if (n == null) {
            n = new UserNotification();
            n.setUser(user);
            n.setType(type);
            n.setGroupKey(groupKey);
            n.setCount(0);
        }
        int count = n.countOrOne() + (n.getId() == null ? 0 : 1);
        n.setCount(count);
        n.setTitle(clip(title.apply(count), 120));
        n.setBody(body == null ? null : clip(body, 300));
        n.setLink(link);
        n.setCreatedAt(clock.get()); // moves it to the top of the list
        return push(user.getId(), repo.save(n));
    }

    // ---------- reading ----------

    @Transactional(readOnly = true)
    public NotificationPage list(User user, Integer page, Integer size, boolean unreadOnly) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        if (!problems.isEmpty()) {
            throw new CommunityFieldException(HttpStatus.BAD_REQUEST, problems);
        }
        PageRequest pr = PageRequest.of(p, n);
        Page<UserNotification> found = unreadOnly
                ? repo.findUnreadForUser(user.getId(), pr)
                : repo.findForUser(user.getId(), pr);
        return new NotificationPage(found.getContent().stream().map(NotificationCenter::toView).toList(), p, n,
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UnreadCount unreadCount(User user) {
        return new UnreadCount(repo.countUnread(user.getId()));
    }

    // ---------- marking ----------

    @Transactional
    public NotificationView markRead(User user, Long id) {
        UserNotification n = repo.findMine(id, user.getId()).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (n.getReadAt() == null) {
            n.setReadAt(clock.get());
            n = repo.save(n);
        }
        return toView(n);
    }

    @Transactional
    public MarkResult markAllRead(User user) {
        return new MarkResult(repo.markAllRead(user.getId(), clock.get()));
    }

    /** Called when the user opens a chat: its grouped notification is read. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int markGroupRead(Long userId, String groupKey) {
        return repo.markGroupRead(userId, groupKey, clock.get());
    }

    @Transactional
    public void delete(User user, Long id) {
        UserNotification n = repo.findMine(id, user.getId()).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        repo.delete(n);
    }

    // ---------- helpers ----------

    private NotificationView push(Long userId, UserNotification saved) {
        NotificationView view = toView(saved);
        gateway.toUser(userId, RealtimeGateway.QUEUE_NOTIFICATIONS, new RealtimeEvent("notification", view));
        return view;
    }

    public static NotificationView toView(UserNotification n) {
        return new NotificationView(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(), n.countOrOne(),
                n.getReadAt() != null, n.getCreatedAt());
    }

    static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
