// Account types: owner, vet, provider and more.
// Feature: Accounts and login.
package com.pettis.auth.model;

/**
 * Account type. A null role on a users row counts as OWNER, so rows created before Module 3 keep working. PROVIDER
 * accounts (Module 3, Zarif) run a vet clinic, grooming, training or pet transport business. VOLUNTEER accounts
 * (Module 3, Pronoy) are animal-welfare volunteers who take part in rescue and foster care.
 */
public enum AccountRole {
    OWNER, VET, PROVIDER, VOLUNTEER
}
