// A finder told the owner "this might be your pet".
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One possible match, sent by a finder. Only the owner of the lost report sees and answers it. */
@Entity
@Table(name = "pet_match_candidates",
        uniqueConstraints = @UniqueConstraint(name = "uq_pet_match_candidates_post_finder_photo",
                columnNames = {"lost_post_id", "finder_id", "finder_photo_url"}),
        indexes = @Index(name = "idx_pet_match_candidates_finder", columnList = "finder_id"))
@Getter
@Setter
@NoArgsConstructor
public class PetMatchCandidate {

    public enum Status { NEW, CONFIRMED, DISMISSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The lost report. No foreign key: a candidate whose report was deleted is ignored. */
    @Column(name = "lost_post_id", nullable = false)
    private Long lostPostId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "finder_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pet_match_candidates_finder"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User finder;

    @Column(name = "finder_photo_url", nullable = false, length = 600)
    private String finderPhotoUrl;

    /** 0 to 100. */
    @Column(nullable = false)
    private int score;

    /** One short sentence per line. */
    @Column(columnDefinition = "TEXT")
    private String reasons;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.NEW;

    @Column(name = "finder_note", length = 300)
    private String finderNote;

    /** An area, never an exact address. */
    @Column(name = "approx_area", length = 100)
    private String approxArea;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
