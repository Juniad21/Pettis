// One account (table users).
// Feature: Accounts and login.
package com.pettis.auth.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(length = 30)
    private String phone;

    /** Private ntfy.sh topic the owner subscribes to for instant scan alerts. */
    @Column(nullable = false, unique = true, length = 60)
    private String ntfyTopic;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Account type (Module 3). Null on rows created before it existed, which count as OWNER. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private AccountRole role;

    /** "Email me about updates" in the settings. Null on rows created before it existed, which counts as on. */
    @Column(name = "email_notifications", columnDefinition = "boolean default true")
    private Boolean emailNotifications = Boolean.TRUE;

    /** True unless the user switched emails off. */
    public boolean wantsEmails() {
        return !Boolean.FALSE.equals(emailNotifications);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    /** role with null treated as OWNER. */
    public AccountRole effectiveRole() {
        return role == null ? AccountRole.OWNER : role;
    }

    public boolean isVet() {
        return role == AccountRole.VET;
    }
}
