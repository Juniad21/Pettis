// The saved traits of a lost pet or of a finder's photo.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * Saved so one photo is analysed only once. sourceId is the report id for LOST_POST (no foreign key: a profile whose
 * report was deleted is simply ignored) and a random number for FOUND_UPLOAD. The last four columns are only filled
 * for a FOUND_UPLOAD; its position is rounded to about 1 km.
 */
@Entity
@Table(name = "pet_trait_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uq_pet_trait_profiles_source",
                columnNames = {"source_type", "source_id"}),
        indexes = {
                @Index(name = "idx_pet_trait_profiles_species", columnList = "source_type, species, created_at"),
                @Index(name = "idx_pet_trait_profiles_uploader", columnList = "uploader_id")
        })
@Getter
@Setter
@NoArgsConstructor
public class PetTraitProfile {

    public enum SourceType { LOST_POST, FOUND_UPLOAD }

    public enum AnalyzedBy { AI, TEXT_FALLBACK }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private SourceType sourceType;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "photo_url", length = 600)
    private String photoUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PetTraits.Species species;

    @Column(name = "breed_guess", length = PetTraits.MAX_BREED)
    private String breedGuess;

    /** Comma separated, for example "BROWN,WHITE". */
    @Column(nullable = false, length = 60)
    private String colors = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PetTraits.Pattern pattern;

    @Enumerated(EnumType.STRING)
    @Column(name = "size_label", length = 10)
    private PetTraits.Size sizeLabel;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private PetTraits.Coat coat;

    @Enumerated(EnumType.STRING)
    @Column(name = "ear_type", nullable = false, length = 10)
    private PetTraits.EarType earType;

    @Column(name = "has_collar", nullable = false)
    private boolean hasCollar;

    @Column(length = PetTraits.MAX_MARKS)
    private String marks;

    @Column(nullable = false)
    private double confidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "analyzed_by", nullable = false, length = 20)
    private AnalyzedBy analyzedBy;

    /** When the traits were last worked out. */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploader_id", foreignKey = @ForeignKey(name = "fk_pet_trait_profiles_uploader"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User uploader;

    @Column(name = "approx_area", length = 100)
    private String approxArea;

    private Double latitude;

    private Double longitude;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public PetTraits traits() {
        List<PetTraits.Color> list = Arrays.stream(colors == null ? new String[0] : colors.split(","))
                .map(c -> PetTraits.parse(PetTraits.Color.class, c, null)).toList();
        return new PetTraits(species, breedGuess, list, pattern, sizeLabel, coat, earType, hasCollar, marks, confidence);
    }

    public void setTraits(PetTraits t) {
        species = t.species();
        breedGuess = t.breedGuess();
        colors = t.colors().stream().map(Enum::name).collect(Collectors.joining(","));
        pattern = t.pattern();
        sizeLabel = t.size();
        coat = t.coat();
        earType = t.earType();
        hasCollar = t.hasCollar();
        marks = t.marks();
        confidence = t.confidence();
    }
}
