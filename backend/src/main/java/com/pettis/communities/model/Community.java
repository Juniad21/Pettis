// One community.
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
 * A pet-related community (Module 2, Mashia). The member count is never stored: it is counted from
 * community_members, so it cannot drift.
 */
@Entity
@Table(name = "communities",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_communities_name", columnNames = "name"),
                @UniqueConstraint(name = "uq_communities_slug", columnNames = "slug")
        },
        indexes = @Index(name = "idx_communities_topic", columnList = "topic"))
@Getter
@Setter
@NoArgsConstructor
public class Community {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    /** URL-friendly form of the name, e.g. "dog-lovers-bangladesh". */
    @Column(nullable = false, length = 80)
    private String slug;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CommunityTopic topic;

    /** Who created it. Deleting that account keeps the community (SET NULL). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", foreignKey = @ForeignKey(name = "fk_communities_created_by"))
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
