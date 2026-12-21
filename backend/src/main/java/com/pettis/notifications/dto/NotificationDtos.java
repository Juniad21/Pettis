// Response shapes for the bell.
// Feature: Notifications.
package com.pettis.notifications.dto;

import com.pettis.notifications.model.NotificationType;
import java.time.Instant;
import java.util.List;

/** The in-app notification bar (bell). No personal data beyond display names inside the title text. */
public final class NotificationDtos {
    private NotificationDtos() {}

    /** link is a path inside the app; count is how many messages an aggregated entry stands for. */
    public record NotificationView(
            Long id, NotificationType type, String title, String body, String link, int count, boolean read,
            Instant createdAt) {}

    public record NotificationPage(List<NotificationView> items, int page, int size, long totalElements,
                                   int totalPages) {}

    public record UnreadCount(long count) {}

    public record MarkResult(int updated) {}
}
