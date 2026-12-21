// A guide saved by a user.
// Feature: Education Hub.
package com.pettis.education.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A guide a user saved (Stage 4). resourceId is a plain column; the user foreign key cascades on delete. */
@Entity
@Table(name = "education_bookmarks",
        uniqueConstraints = @UniqueConstraint(name = "uk_education_bookmark_user_resource",
                columnNames = {"user_id", "resource_id"}))
@Getter
@Setter
@NoArgsConstructor
public class EducationBookmark {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
