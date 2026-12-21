// One AI picture.
// Feature: AI Pet Images.
package com.pettis.aistudio.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One picture made in the AI Pet Studio (Module 3, Moune). petId is a plain id of one of the user's own pets. */
@Entity
@Table(name = "ai_images",
        indexes = @Index(name = "idx_ai_images_user_created", columnList = "user_id, created_at"))
@Getter
@Setter
@NoArgsConstructor
public class AiImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    private Long petId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StylePreset stylePreset;

    @Column(length = 300)
    private String userPrompt;

    @Column(nullable = false, length = 1200)
    private String finalPrompt;

    @Column(length = 600)
    private String sourceImageUrl;

    @Column(nullable = false, length = 600)
    private String resultUrl;

    @Column(nullable = false, length = 80)
    private String model;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
