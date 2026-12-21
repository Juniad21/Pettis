// One photo or video of a post.
// Feature: Pet Posts.
package com.pettis.posts.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A photo or video of a pet post, stored on Cloudinary (publicId set) or in the local uploads folder. */
@Entity
@Table(name = "post_media", indexes = @Index(name = "idx_post_media_post_id", columnList = "post_id"))
@Getter
@Setter
@NoArgsConstructor
public class PostMedia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_media_post"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PetPost post;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PostMediaType type;

    @Column(nullable = false, length = 600)
    private String url;

    /** Cloudinary public id; null for locally stored files. */
    @Column(name = "public_id", length = 255)
    private String publicId;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
