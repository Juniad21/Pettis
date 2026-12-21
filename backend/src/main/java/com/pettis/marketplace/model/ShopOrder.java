// One order.
// Feature: Marketplace.
package com.pettis.marketplace.model;

import com.pettis.auth.model.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** A marketplace order (Module 3, Anik). Cash on Delivery only: Pettis takes no payments. */
@Entity
@Table(name = "shop_orders", indexes = {
        @Index(name = "idx_shop_orders_user_id", columnList = "user_id"),
        @Index(name = "idx_shop_orders_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class ShopOrder {

    public static final String PAYMENT_COD = "COD";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private OrderStatus status = OrderStatus.PLACED;

    @Column(nullable = false, length = 100)
    private String deliveryName;

    @Column(nullable = false, length = 20)
    private String deliveryPhone;

    @Column(nullable = false, length = 250)
    private String deliveryAddress;

    @Column(nullable = false, length = 60)
    private String city;

    @Column(length = 300)
    private String note;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 10)
    private String paymentMethod = PAYMENT_COD;

    /** Set when the order reaches DELIVERED. */
    private Instant deliveredAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @BatchSize(size = 50)
    private List<OrderLine> lines = new ArrayList<>();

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
