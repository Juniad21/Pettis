// One report about a post.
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
 * A user's report of a pet post, one per (post, reporter). A post with 3 or more reports is hidden from everyone
 * except its author (filtered in the queries; reports and posts are never deleted for this).
 */
@Entity
@Table(name = "post_reports",
        uniqueConstraints = @UniqueConstraint(name = "uq_post_reports_post_reporter",
                columnNames = {"post_id", "reporter_id"}),
        indexes = @Index(name = "idx_post_reports_reporter_id", columnList = "reporter_id"))
@Getter
@Setter
@NoArgsConstructor
public class PostReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_reports_post"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PetPost post;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false, foreignKey = @ForeignKey(name = "fk_post_reports_reporter"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PostReportReason reason;

    @Column(length = 300)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
