// One pet that needs a home.
// Feature: Pet Adoption.
package com.pettis.adoption.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A pet offered for adoption (Module 3). petId is a plain nullable column, not a foreign key: deleting the pet
 * must never delete the listing. Photo URLs are stored newline-separated in one text column (at most 5).
 */
@Entity
@Table(name = "adoption_listings", indexes = {
        @Index(name = "idx_adoption_listings_poster_id", columnList = "poster_id"),
        @Index(name = "idx_adoption_listings_status", columnList = "status"),
        @Index(name = "idx_adoption_listings_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class AdoptionListing {

    public static final int MAX_PHOTOS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poster_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User poster;

    /** Optional link to one of the poster's pets. Not a foreign key on purpose. */
    @Column(name = "pet_id")
    private Long petId;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AdoptionSpecies species;

    @Column(length = 60)
    private String breed;

    private Integer ageMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AdoptionGender gender = AdoptionGender.UNKNOWN;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private AdoptionSize size;

    @Column(nullable = false)
    private boolean vaccinated;

    @Column(nullable = false)
    private boolean neutered;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(length = 120)
    private String area;

    // MODIFY: a new field is a new column, added by Hibernate at the next start. Keep it nullable for the old rows:
    //   @Column(length = 40)
    //   private String color;
    // Next: AdoptionDtos -> AdoptionService (applyFields, toView) -> AdoptionForm.js -> AdoptionDetailPage.js.
    @Column(length = 300)
    private String reason;

    @Column(columnDefinition = "text")
    private String photoUrls;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AdoptionListingStatus status = AdoptionListingStatus.AVAILABLE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public List<String> photoList() {
        if (photoUrls == null || photoUrls.isBlank()) {
            return List.of();
        }
        return Arrays.stream(photoUrls.split("\n")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public void replacePhotos(List<String> urls) {
        photoUrls = urls == null || urls.isEmpty() ? null : String.join("\n", urls);
    }
}
