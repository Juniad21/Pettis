// One progress note of a case.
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

/** One entry in a rescue case's timeline. */
@Entity
@Table(name = "rescue_updates", indexes = {
        @Index(name = "idx_rescue_updates_case_id", columnList = "case_id")
})
@Getter
@Setter
@NoArgsConstructor
public class RescueUpdate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private RescueCase rescueCase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    @Column(nullable = false, length = 400)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(length = 15)
    private RescueStatus statusAfter;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
