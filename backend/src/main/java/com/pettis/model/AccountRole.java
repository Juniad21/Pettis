package com.pettis.model;

/**
 * Account type. A null role on a users row counts as OWNER, so rows created before Module 3 keep working. PROVIDER
 * accounts (Module 3, Zarif) run a vet clinic, grooming, training or pet transport business.
 */
public enum AccountRole {
    OWNER, VET, PROVIDER
}
