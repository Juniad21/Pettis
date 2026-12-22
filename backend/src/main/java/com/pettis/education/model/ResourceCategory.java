// Topics of guides.
// Feature: Education Hub.
package com.pettis.education.model;

/** Topic of an Education Hub guide (Stage 4). Stored by name. */
public enum ResourceCategory {
    FEEDING("Feeding"),
    TRAINING("Training"),
    GROOMING("Grooming"),
    HEALTH("Health"),
    SAFETY("Safety"),
    BEHAVIOUR("Behaviour"),
    FIRST_AID("First aid");

    private final String label;

    ResourceCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
