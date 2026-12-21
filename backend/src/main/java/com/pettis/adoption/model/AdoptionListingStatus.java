// Where a listing stands.
// Feature: Pet Adoption.
package com.pettis.adoption.model;

/** Adoption listing lifecycle. PENDING means the poster put it on hold; ADOPTED is final. */
public enum AdoptionListingStatus {
    AVAILABLE, PENDING, ADOPTED, WITHDRAWN
}
