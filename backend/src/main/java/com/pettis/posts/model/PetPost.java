// One post.
// Feature: Pet Posts.
package com.pettis.posts.model;

import com.pettis.auth.model.User;
import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A pet post with photos, videos and a caption (Module 2, Pronoy). Deleting is soft: the row stays with
 * deleted = true. Like, comment and report counts are always counted from their tables, never stored here.
 */
@Entity
@Table(name = "pet_posts", indexes = {
        @Index(name = "idx_pet_posts_author_id", columnList = "author_id"),
        @Index(name = "idx_pet_posts_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class PetPost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pet_posts_author"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    /** Optional: one of the author's own pets. Deleting the pet keeps the post (and its name/species snapshot). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pet_id", foreignKey = @ForeignKey(name = "fk_pet_posts_pet"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Pet pet;

    @Column(nullable = false, length = 2000)
    private String caption;

    /** Snapshot copied from the pet when one is chosen, otherwise free text. */
    @Column(name = "pet_name", length = 60)
    private String petName;

    @Column(length = 40)
    private String species;

    /** Up to 5 lowercase tags, comma separated ("dog,walk"). Null when there are none. */
    @Column(length = 130)
    private String tags;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PostVisibility visibility = PostVisibility.PUBLIC;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(nullable = false)
    private boolean deleted = false;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
