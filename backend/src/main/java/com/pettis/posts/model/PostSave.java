// One saved post.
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

/** A bookmark: the user saved the post to find it again under "Saved". One row per (post, user). */
@Entity
@Table(name = "post_saves",
        uniqueConstraints = @UniqueConstraint(name = "uq_post_saves_post_user", columnNames = {"post_id", "user_id"}),
        indexes = @Index(name = "idx_post_saves_user_id", columnList = "user_id"))
@Getter
@Setter
@NoArgsConstructor
public class PostSave {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_saves_post"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PetPost post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_saves_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
