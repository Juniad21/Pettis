// One pet care challenge.
// Feature: Games and Challenges.
package com.pettis.play.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A pet care challenge (Module 3, Moune): do it targetCount times (1 to 7) in the period to earn its points. */
@Entity
@Table(name = "challenges")
@Getter
@Setter
@NoArgsConstructor
public class Challenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 300)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChallengeKind kind;

    @Column(nullable = false)
    private int targetCount = 1;

    @Column(nullable = false)
    private int points;

    @Column(nullable = false)
    private boolean requiresPhoto = false;

    @Column(nullable = false)
    private boolean active = true;
}
