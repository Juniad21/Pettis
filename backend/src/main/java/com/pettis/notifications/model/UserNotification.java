// One entry in the notification bell.
// Feature: Notifications.
package com.pettis.notifications.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * One entry of the in-app notification bar. groupKey ("room:5", "dm:12") lets several new messages share one unread
 * notification ("5 new messages in ..."); count says how many it stands for. Not related to the ntfy push service.
 */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_user_created", columnList = "user_id, created_at"),
        @Index(name = "idx_notifications_user_group", columnList = "user_id, group_key")
})
@Getter
@Setter
@NoArgsConstructor
public class UserNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_notifications_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationType type;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 300)
    private String body;

    /** A path inside the app, e.g. "/communities/messages?c=12". Never an external URL. */
    @Column(length = 300)
    private String link;

    @Column(name = "group_key", length = 80)
    private String groupKey;

    @Column(name = "item_count")
    private Integer count = 1;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public int countOrOne() {
        return count == null || count < 1 ? 1 : count;
    }
}
