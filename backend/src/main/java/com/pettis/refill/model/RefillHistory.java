// One past refill.
// Feature: Smart Refill.
package com.pettis.refill.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** One delivered order that refilled a plan; SMART plans learn their interval from the gaps between these. */
@Entity
@Table(name = "refill_history", uniqueConstraints = @UniqueConstraint(name = "uq_refill_history_plan_order",
        columnNames = {"plan_id", "order_id"}))
@Getter
@Setter
@NoArgsConstructor
public class RefillHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private RefillPlan plan;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private Instant deliveredAt;
}
