// Products, cart and orders.
// Feature: Marketplace.
package com.pettis.marketplace.controller;

import com.pettis.auth.model.User;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.marketplace.service.CartService;
import com.pettis.marketplace.service.ProductCatalogService;
import com.pettis.marketplace.service.ShopOrderService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Pettis marketplace (Module 3, Anik): browsing, cart and Cash-on-Delivery orders. Carts and orders are always the
 * caller's own; another user's order is a 404. Smart Refill lives in RefillController under /api/shop/refills.
 */
@RestController
@RequestMapping("/api/shop")
public class ShopController {

    private final ProductCatalogService catalog;
    private final CartService cart;
    private final ShopOrderService orders;

    public ShopController(ProductCatalogService catalog, CartService cart, ShopOrderService orders) {
        this.catalog = catalog;
        this.cart = cart;
        this.orders = orders;
    }

    // ---------- browsing ----------

    @GetMapping("/products")
    public ProductPage products(@RequestParam(required = false) String q,
                                @RequestParam(required = false) String category,
                                @RequestParam(required = false) String petType,
                                @RequestParam(required = false) BigDecimal minPrice,
                                @RequestParam(required = false) BigDecimal maxPrice,
                                @RequestParam(required = false) Boolean inStock,
                                @RequestParam(required = false) String sort,
                                @RequestParam(required = false) Integer page,
                                @RequestParam(required = false) Integer size) {
        return catalog.browse(q, category, petType, minPrice, maxPrice, inStock, sort, page, size);
    }

    @GetMapping("/products/{id}")
    public ProductDetail product(@PathVariable Long id) {
        return catalog.detail(id);
    }

    @GetMapping("/categories")
    public List<CategoryCount> categories() {
        return catalog.categories();
    }

    @GetMapping("/recommended")
    public RecommendedView recommended(@AuthenticationPrincipal User user, @RequestParam Long petId) {
        return catalog.recommended(user, petId);
    }

    // ---------- cart ----------

    @GetMapping("/cart")
    public CartView cart(@AuthenticationPrincipal User user) {
        return cart.view(user);
    }

    /** Sets the quantity of one product (0 removes it). */
    @PutMapping("/cart/{productId}")
    public CartView setQuantity(@AuthenticationPrincipal User user, @PathVariable Long productId,
                                @RequestBody(required = false) CartQuantityRequest req) {
        return cart.setQuantity(user, productId, req);
    }

    @DeleteMapping("/cart")
    public CartView clearCart(@AuthenticationPrincipal User user) {
        return cart.clear(user);
    }

    // ---------- orders ----------

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderView placeOrder(@AuthenticationPrincipal User user,
                                @RequestBody(required = false) PlaceOrderRequest req) {
        return orders.place(user, req);
    }

    @GetMapping("/orders")
    public OrderPage orders(@AuthenticationPrincipal User user,
                            @RequestParam(required = false) Integer page,
                            @RequestParam(required = false) Integer size) {
        return orders.list(user, page, size);
    }

    @GetMapping("/orders/{id}")
    public OrderView order(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orders.get(user, id);
    }

    @PatchMapping("/orders/{id}/cancel")
    public OrderView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orders.cancel(user, id);
    }

    /** Development only: 404 unless app.seed.enabled=true. */
    @PatchMapping("/orders/{id}/advance")
    public OrderView advance(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orders.advance(user, id);
    }
}
