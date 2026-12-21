// One pet that needs a foster home.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A request for temporary foster care (Module 3, Pronoy). Volunteers who can foster offer; the poster accepts one
 * (optimistic lock on {@link #version}).
 */
@Entity
@Table(name = "foster_requests", indexes = {
        @Index(name = "idx_foster_requests_poster_id", columnList = "poster_id"),
        @Index(name = "idx_foster_requests_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class FosterRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poster_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User poster;

    private Long rescueCaseId;

    @Column(nullable = false, length = 40)
    private String species;

    @Column(nullable = false, length = 500)
    private String animalDescription;

    @Column(length = 400)
    private String careNeeded;

    @Column(nullable = false)
    private int estimatedDays;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 80)
    private String area;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FosterStatus status = FosterStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_volunteer_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User matchedVolunteer;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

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
