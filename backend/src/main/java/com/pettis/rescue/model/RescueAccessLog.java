// One look at a pet's details by a volunteer.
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

/** One volunteer scan of a pet's tag, shown to the pet's owner in Privacy and Access. */
@Entity
@Table(name = "rescue_access_logs", indexes = {
        @Index(name = "idx_rescue_access_logs_pet_id", columnList = "pet_id"),
        @Index(name = "idx_rescue_access_logs_volunteer_id", columnList = "volunteer_id")
})
@Getter
@Setter
@NoArgsConstructor
public class RescueAccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "volunteer_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User volunteer;

    @Column(name = "pet_id", nullable = false)
    private Long petId;

    @Column(nullable = false, length = 20)
    private String tagCode;

    private Double latitude;

    private Double longitude;

    @Column(nullable = false)
    private boolean medicalShown;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
