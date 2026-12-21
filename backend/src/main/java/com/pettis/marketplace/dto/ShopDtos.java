// Shapes for the shop and refills.
// Feature: Marketplace.
package com.pettis.marketplace.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Marketplace and Smart Refill (Module 3, Anik). Money is BDT with scale 2; payment is Cash on Delivery only. */
public final class ShopDtos {

    private ShopDtos() {
    }

    // ---------- products ----------

    public record ProductCard(Long id, String name, String slug, String category, String petType, String brand,
                              String packSizeLabel, int packUnits, BigDecimal price, int stock, boolean inStock,
                              String imageUrl, double averageRating, int ratingCount) {}

    public record ProductDetail(Long id, String name, String slug, String category, String petType, String brand,
                                String description, String packSizeLabel, int packUnits, BigDecimal price, int stock,
                                boolean inStock, String imageUrl, double averageRating, int ratingCount,
                                Instant createdAt, List<ProductCard> related) {}

    public record ProductPage(List<ProductCard> items, int page, int size, long totalElements, int totalPages) {}

    public record CategoryCount(String category, String label, long count) {}

    public record RecommendedView(Long petId, String petName, String petType, List<ProductCard> items) {}

    // ---------- cart ----------

    public record CartQuantityRequest(Integer quantity) {}

    public record CartLine(Long productId, String name, String category, String petType, String packSizeLabel,
                           String imageUrl, BigDecimal unitPrice, int quantity, BigDecimal lineTotal, int stock,
                           boolean active, boolean available) {}

    public record CartView(List<CartLine> items, int itemCount, BigDecimal subtotal, BigDecimal total,
                           String currency, String paymentMethod, boolean canCheckout) {}

    // ---------- orders ----------

    public record PlaceOrderRequest(String deliveryName, String deliveryPhone, String deliveryAddress, String city,
                                    String note) {}

    public record OrderLineView(Long id, Long productId, String productName, BigDecimal unitPrice, int quantity,
                                BigDecimal lineTotal) {}

    public record OrderView(Long id, String status, String deliveryName, String deliveryPhone, String deliveryAddress,
                            String city, String note, BigDecimal totalAmount, String currency, String paymentMethod,
                            int itemCount, List<OrderLineView> lines, Instant createdAt, Instant updatedAt,
                            Instant deliveredAt, boolean canCancel, boolean canAdvance) {}

    public record OrderPage(List<OrderView> items, int page, int size, long totalElements, int totalPages) {}

    // ---------- smart refill ----------

    public record RefillPlanRequest(Long productId, Long petId, Integer quantity, String mode, Integer intervalDays,
                                    BigDecimal dailyUsage, Integer remindDaysBefore) {}

    public record RefillPetBrief(Long id, String name, String species, String photoUrl) {}

    /** dueState: OVERDUE, DUE_SOON, ON_TRACK or PAUSED. */
    public record RefillPlanView(Long id, ProductCard product, RefillPetBrief pet, int quantity, String mode,
                                 int intervalDays, BigDecimal dailyUsage, String status, String dueState,
                                 int remindDaysBefore, Instant lastOrderedAt, LocalDate nextDueDate,
                                 long daysUntilDue, int deliveriesTracked, Instant createdAt) {}

    public record BulkReorderRequest(List<Long> planIds) {}

    public record SkippedRefill(Long planId, String productName, String reason) {}

    public record BulkReorderResult(CartView cart, int added, List<SkippedRefill> skipped) {}
}
