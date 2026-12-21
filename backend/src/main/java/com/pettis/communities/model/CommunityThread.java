// One discussion.
// Feature: Communities.
package com.pettis.communities.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A group discussion inside a community. title and body are the opening post; replies are CommunityPost rows.
 * The reply count is never stored (counted from community_posts).
 */
@Entity
@Table(name = "community_threads", indexes = {
        @Index(name = "idx_community_threads_community_id", columnList = "community_id"),
        @Index(name = "idx_community_threads_author_id", columnList = "author_id")
})
@Getter
@Setter
@NoArgsConstructor
public class CommunityThread {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "community_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_community_threads_community"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Community community;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, foreignKey = @ForeignKey(name = "fk_community_threads_author"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 3000)
    private String body;

    @Column(nullable = false)
    private boolean pinned = false;

    @Column(nullable = false)
    private boolean locked = false;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Creation time, then the time of the newest reply. */
    @Column(nullable = false)
    private Instant lastActivityAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (lastActivityAt == null) {
            lastActivityAt = createdAt;
        }
    }
}
