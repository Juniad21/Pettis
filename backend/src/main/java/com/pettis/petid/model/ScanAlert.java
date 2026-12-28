// One scan of a pet's tag, with time and place.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "scan_alerts")
@Getter
@Setter
@NoArgsConstructor
public class ScanAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many scans belong to one pet (foreign key pet_id)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @Column(nullable = false)
    private Instant scannedAt;

    /** Filled in only if the finder taps "Share my location" on the public page. */
    private Double latitude;
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private AlertStatus status = AlertStatus.NEW;

    /** True when the external ntfy notification was delivered successfully. */
    @Column(nullable = false)
    private boolean notified;

    @Column(length = 300)
    private String userAgent;
}
