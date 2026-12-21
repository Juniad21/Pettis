// The notification bell: list, unread count and mark as read.
// Feature: Notifications.
package com.pettis.notifications.controller;

import com.pettis.auth.model.User;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.notifications.dto.NotificationDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** The notification bar (bell). Only the caller's own notifications; anyone else's is a 404. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationCenter notifications;

    public NotificationController(NotificationCenter notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public NotificationPage list(@AuthenticationPrincipal User user,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer size,
                                 @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return notifications.list(user, page, size, unreadOnly);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal User user) {
        return notifications.unreadCount(user);
    }

    @PatchMapping("/{id}/read")
    public NotificationView read(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return notifications.markRead(user, id);
    }

    @PatchMapping("/read-all")
    public MarkResult readAll(@AuthenticationPrincipal User user) {
        return notifications.markAllRead(user);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        notifications.delete(user, id);
    }
}
