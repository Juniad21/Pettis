// One refill plan.
// Feature: Smart Refill.
package com.pettis.refill.model;

import com.pettis.auth.model.User;
import com.pettis.marketplace.model.Product;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A Smart Refill plan (Module 3, Anik): a product the owner buys again every intervalDays. petId is a plain nullable
 * column (no foreign key), so deleting a pet never touches plans or Pet.java. Plans never create orders: a reorder
 * only fills the cart.
 */
@Entity
@Table(name = "refill_plans", uniqueConstraints = @UniqueConstraint(name = "uq_refill_plans_user_product_pet",
        columnNames = {"user_id", "product_id", "pet_id"}), indexes = {
        @Index(name = "idx_refill_plans_user_id", columnList = "user_id"),
        @Index(name = "idx_refill_plans_status_due", columnList = "status, next_due_date")
})
@Getter
@Setter
@NoArgsConstructor
public class RefillPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Product product;

    @Column(name = "pet_id")
    private Long petId;

    /** Packs per refill, 1 to 10. */
    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int intervalDays;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private RefillMode mode = RefillMode.FIXED;

    /** Units per day the owner entered (SMART mode). */
    @Column(precision = 8, scale = 2)
    private BigDecimal dailyUsage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private RefillStatus status = RefillStatus.ACTIVE;

    @Column(nullable = false)
    private int remindDaysBefore = 3;

    private Instant lastOrderedAt;

    @Column(name = "next_due_date", nullable = false)
    private LocalDate nextDueDate;

    /** The due date a reminder was last sent for: one reminder per cycle. */
    private LocalDate lastReminderForDate;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
