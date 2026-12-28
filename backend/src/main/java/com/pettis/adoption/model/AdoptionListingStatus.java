// Where a listing stands.
// Feature: Pet Adoption.
package com.pettis.adoption.model;

/** Adoption listing lifecycle. PENDING means the poster put it on hold; ADOPTED is final. */
// MODIFY: a new value (at most 10 letters) also goes in LISTING_STATUS of lib/careFormat.js. Remove the old check rule once:
//   alter table adoption_listings drop constraint if exists adoption_listings_status_check;
public enum AdoptionListingStatus {
    AVAILABLE, PENDING, ADOPTED, WITHDRAWN
}
