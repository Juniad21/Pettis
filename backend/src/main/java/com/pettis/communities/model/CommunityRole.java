// Owner, moderator or member.
// Feature: Communities.
package com.pettis.communities.model;

/** A member's role in one community. Exactly one OWNER per community (the creator, until ownership is transferred). */
public enum CommunityRole {
    OWNER,
    MODERATOR,
    MEMBER;

    /** OWNER and MODERATOR can pin, lock and remove any post in their community. */
    public boolean canModerate() {
        return this == OWNER || this == MODERATOR;
    }
}
