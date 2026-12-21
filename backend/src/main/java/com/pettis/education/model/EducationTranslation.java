// A guide in another language.
// Feature: Education Hub.
package com.pettis.education.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A guide in another language (Stage 4). resourceId is a plain column with no foreign key.
 * One row per (resource, language): an API translation is stored once and never paid for again.
 */
@Entity
@Table(name = "education_translations",
        uniqueConstraints = @UniqueConstraint(name = "uk_education_translation_resource_lang",
                columnNames = {"resource_id", "lang"}))
@Getter
@Setter
@NoArgsConstructor
public class EducationTranslation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    @Column(name = "lang", nullable = false, length = 5)
    private String lang;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 400)
    private String summary;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TranslationSource source;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
