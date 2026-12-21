// One reply in a thread.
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

/** A reply in a discussion thread. Deleting is soft: the row stays and is shown as "[removed]". */
@Entity
@Table(name = "community_posts", indexes = {
        @Index(name = "idx_community_posts_thread_id", columnList = "thread_id"),
        @Index(name = "idx_community_posts_author_id", columnList = "author_id")
})
@Getter
@Setter
@NoArgsConstructor
public class CommunityPost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "thread_id", nullable = false, foreignKey = @ForeignKey(name = "fk_community_posts_thread"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CommunityThread thread;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, foreignKey = @ForeignKey(name = "fk_community_posts_author"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    @Column(nullable = false, length = 2000)
    private String body;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant editedAt;

    @Column(nullable = false)
    private boolean deleted = false;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
