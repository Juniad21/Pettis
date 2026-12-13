package com.pettis.model;

/** Account type. A null role on a users row counts as OWNER, so rows created before Module 3 keep working. */
public enum AccountRole {
    OWNER, VET
}
