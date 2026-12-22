// One vaccine given to a pet, with its next date.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.model;

import com.pettis.petid.model.Pet;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "vaccinations")
@Getter
@Setter
@NoArgsConstructor
public class Vaccination {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ON DELETE CASCADE in the database, so deleting a pet removes its records without touching Pet.java. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Column(nullable = false, length = 100)
    private String vaccineName;

    @Column(nullable = false)
    private LocalDate vaccinatedOn;

    private LocalDate nextDueOn;

    @Column(length = 600)
    private String certificateUrl;

    @Column(length = 500)
    private String notes;

    @Column(nullable = false)
    private boolean reminderEnabled = false;

    /** How many days before nextDueOn the reminder email goes out (1..30). */
    @Column(nullable = false)
    private int reminderDaysBefore = 7;

    /** The due date a reminder was already emailed for. Prevents sending the same reminder twice. */
    private LocalDate lastReminderFor;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
