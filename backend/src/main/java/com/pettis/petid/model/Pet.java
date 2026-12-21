// One pet profile with its tag code.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pets")
@Getter
@Setter
@NoArgsConstructor
public class Pet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(nullable = false, length = 40)
    private String species;

    @Column(length = 60)
    private String breed;

    @Column(nullable = false)
    private Integer ageYears;

    @Column(length = 600)
    private String photoUrl;

    @Column(nullable = false, length = 100)
    private String ownerName;

    @Column(nullable = false, length = 30)
    private String ownerPhone;

    @Column(length = 1000)
    private String careNotes;

    @Column(nullable = false)
    private boolean alertsEnabled = true;

    /** Short unique code printed on the tag and used in the public URL, e.g. PET-7K2MNG. */
    @Column(nullable = false, unique = true, length = 20)
    private String tagCode;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "pet", cascade = CascadeType.REMOVE, orphanRemoval = true)
    private List<ScanAlert> scanAlerts = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
