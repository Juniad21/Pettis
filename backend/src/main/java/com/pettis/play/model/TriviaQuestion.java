// One trivia question.
// Feature: Games and Challenges.
package com.pettis.play.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One Pet Trivia question (Module 3, Moune). correctIndex (0 to 3) never leaves the server before grading. */
@Entity
@Table(name = "trivia_questions")
@Getter
@Setter
@NoArgsConstructor
public class TriviaQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 300)
    private String text;

    @Column(nullable = false, length = 150)
    private String optionA;

    @Column(nullable = false, length = 150)
    private String optionB;

    @Column(nullable = false, length = 150)
    private String optionC;

    @Column(nullable = false, length = 150)
    private String optionD;

    @Column(nullable = false)
    private int correctIndex;

    @Column(nullable = false, length = 400)
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TriviaCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TriviaDifficulty difficulty;

    @Column(nullable = false)
    private boolean active = true;

    public java.util.List<String> options() {
        return java.util.List.of(optionA, optionB, optionC, optionD);
    }
}
