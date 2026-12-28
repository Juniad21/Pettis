// Species of a listed pet.
// Feature: Pet Adoption.
package com.pettis.adoption.model;

/** Species of a pet listed for adoption. */
// MODIFY: a new value (at most 10 letters) also goes in SPECIES of lib/careFormat.js. Remove the old check rule once:
//   alter table adoption_listings drop constraint if exists adoption_listings_species_check;
public enum AdoptionSpecies {
    DOG, CAT, BIRD, RABBIT, OTHER
}
