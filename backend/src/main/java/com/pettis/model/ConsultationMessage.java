package com.pettis.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One chat message inside a consultation. Text, a photo, or both. */
@Entity
@Table(name = "consultation_messages", indexes = {
        @Index(name = "idx_consultation_messages_consultation_id", columnList = "consultation_id"),
        @Index(name = "idx_consultation_messages_sender_id", columnList = "sender_id")
})
@Getter
@Setter
@NoArgsConstructor
public class ConsultationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consultation_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Consultation consultation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User sender;

    @Column(length = 1000)
    private String body;

    @Column(length = 600)
    private String imageUrl;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
