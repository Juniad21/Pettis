// One pet care guide.
// Feature: Education Hub.
package com.pettis.education.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One pet-care guide of the Education Hub (Stage 4), in its original language. */
@Entity
@Table(name = "education_resources")
@Getter
@Setter
@NoArgsConstructor
public class EducationResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 400)
    private String summary;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ResourceCategory category;

    /** Dog, Cat, Bird, Rabbit... or "All" for guides that apply to every pet. */
    @Column(nullable = false, length = 30)
    private String species;

    /** Language code the guide was written in. */
    @Column(nullable = false, length = 5)
    private String language = "en";

    /** Optional YouTube search text for related videos. */
    @Column(length = 100)
    private String videoQuery;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
