// Kinds of pet services on the map.
// Feature: Nearby Services.
package com.pettis.nearby.model;

/** Kinds of pet services on the Nearby Services Map (Module 2, Anik). */
public enum NearbyCategory {
    VET_CLINIC("Vet clinics"),
    PET_HOSPITAL("Pet hospitals"),
    PET_STORE("Pet stores"),
    GROOMING("Grooming"),
    TRAINING_BOARDING("Training and boarding"),
    OTHER("Other");

    private final String label;

    NearbyCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
