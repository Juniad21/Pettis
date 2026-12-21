// A place saved by a user.
// Feature: Nearby Services.
package com.pettis.nearby.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A place a user saved on the Nearby Services Map (Module 2, Anik). Only the place id, a display name and the
 * category are stored, never addresses or ratings, so details always come fresh from Google or the sample table.
 */
@Entity
@Table(name = "nearby_saved_places",
        uniqueConstraints = @UniqueConstraint(name = "uk_nearby_saved_place_user_place",
                columnNames = {"user_id", "place_id"}))
@Getter
@Setter
@NoArgsConstructor
public class NearbySavedPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    /** The Google place id, or "sample-{id}" for a sample directory entry. */
    @Column(name = "place_id", nullable = false, length = 200)
    private String placeId;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NearbyCategory category;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
