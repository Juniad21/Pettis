// Kinds of product.
// Feature: Marketplace.
package com.pettis.marketplace.model;

/** Marketplace product categories (Module 3, Anik). Stored by name. */
public enum ProductCategory {
    FOOD("Food"),
    TREATS("Treats"),
    TOYS("Toys"),
    ACCESSORIES("Accessories"),
    GROOMING("Grooming"),
    HEALTH_CARE("Health care"),
    LITTER("Litter"),
    BEDDING("Bedding");

    private final String label;

    ProductCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
