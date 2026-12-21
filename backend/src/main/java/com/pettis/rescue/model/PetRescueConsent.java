// Whether volunteers may see a pet's medical summary.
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
 * The owner's choice whether volunteers who scan this pet's tag may see a medical summary. Off unless the owner
 * turns it on. petId is a plain id (no foreign key), so Pet.java stays untouched.
 */
@Entity
@Table(name = "pet_rescue_consents")
@Getter
@Setter
@NoArgsConstructor
public class PetRescueConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long petId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @Column(nullable = false)
    private boolean shareMedicalWithVolunteers = false;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
