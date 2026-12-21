// One like.
// Feature: Pet Posts.
package com.pettis.posts.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A like on a pet post, one row per (post, user). Unliking sets active = false instead of deleting the row, so the
 * author is notified only the first time a user ever likes the post. Counts use active rows only.
 */
@Entity
@Table(name = "post_likes",
        uniqueConstraints = @UniqueConstraint(name = "uq_post_likes_post_user", columnNames = {"post_id", "user_id"}),
        indexes = @Index(name = "idx_post_likes_user_id", columnList = "user_id"))
@Getter
@Setter
@NoArgsConstructor
public class PostLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_likes_post"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PetPost post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_likes_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
