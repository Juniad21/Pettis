// One product in the shop.
// Feature: Marketplace.
package com.pettis.marketplace.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A marketplace product (Module 3, Anik). Prices are BDT with scale 2. Inactive products are never shown. */
@Entity
@Table(name = "products", indexes = {
        @Index(name = "idx_products_category", columnList = "category"),
        @Index(name = "idx_products_pet_type", columnList = "pet_type"),
        @Index(name = "idx_products_name", columnList = "name")
}, uniqueConstraints = @UniqueConstraint(name = "uq_products_slug", columnNames = "slug"))
@Getter
@Setter
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 140)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "pet_type", nullable = false, length = 10)
    private ProductPetType petType;

    @Column(length = 60)
    private String brand;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** For example "3 kg" or "pack of 12". */
    @Column(nullable = false, length = 40)
    private String packSizeLabel;

    /** Daily servings or units in one pack; used by Smart Refill estimates. */
    @Column(nullable = false)
    private int packUnits = 1;

    @Column(nullable = false)
    private int stock;

    @Column(length = 600)
    private String imageUrl;

    @Column(nullable = false)
    private boolean active = true;

    /** Display only; there is no rating UI. */
    @Column(nullable = false)
    private double averageRating;

    @Column(nullable = false)
    private int ratingCount;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
