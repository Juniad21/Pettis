// The cart of one user.
// Feature: Marketplace.
package com.pettis.marketplace.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.marketplace.model.CartItem;
import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ShopOrder;
import com.pettis.marketplace.repository.CartItemRepository;
import com.pettis.marketplace.repository.ProductRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The marketplace cart (Module 3, Anik). One row per user and product; totals are always computed here from the
 * current product prices, never sent by the client.
 */
@Service
public class CartService {

    public static final int MAX_QUANTITY = 20;
    public static final int MAX_LINES = 50;
    public static final String CURRENCY = "BDT";

    private final CartItemRepository items;
    private final ProductRepository products;

    public CartService(CartItemRepository items, ProductRepository products) {
        this.items = items;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public CartView view(User user) {
        return toView(items.findForUser(user));
    }

    /** Sets the quantity of one product: adds it, changes it, or removes it with quantity 0. */
    @Transactional
    public CartView setQuantity(User user, Long productId, CartQuantityRequest req) {
        if (req == null || req.quantity() == null) {
            throw new CareFieldException("quantity", "Enter a quantity");
        }
        int q = req.quantity();
        if (q < 0 || q > MAX_QUANTITY) {
            throw new CareFieldException("quantity", "Quantity must be between 0 and " + MAX_QUANTITY);
        }
        Product p = products.findById(productId).orElseThrow(() -> ApiException.notFound(ProductCatalogService.NOT_FOUND));
        CartItem existing = items.findByUserAndProduct(user, p).orElse(null);
        if (q == 0) {
            if (existing != null) {
                items.delete(existing);
                items.flush();
            }
            return view(user);
        }
        if (!p.isActive()) {
            throw new CareFieldException("quantity", "This product is no longer available");
        }
        if (p.getStock() <= 0) {
            throw new CareFieldException("quantity", "This product is out of stock");
        }
        if (q > p.getStock()) {
            throw new CareFieldException("quantity", "Only " + p.getStock() + " left in stock");
        }
        if (existing == null && items.countByUser(user) >= MAX_LINES) {
            throw new CareFieldException("quantity", "Your cart can hold at most " + MAX_LINES + " different products");
        }
        save(user, p, existing, q);
        return view(user);
    }

    @Transactional
    public CartView clear(User user) {
        items.deleteForUser(user);
        return view(user);
    }

    /**
     * Adds up to qty more of the product (used by refill reorders), capped by stock and MAX_QUANTITY. Returns null
     * when something was added, otherwise the reason nothing could be.
     */
    @Transactional
    public String addUpTo(User user, Product p, int qty) {
        if (!p.isActive()) {
            return "\"" + p.getName() + "\" is no longer available";
        }
        if (p.getStock() <= 0) {
            return "\"" + p.getName() + "\" is out of stock";
        }
        CartItem existing = items.findByUserAndProduct(user, p).orElse(null);
        int current = existing == null ? 0 : existing.getQuantity();
        int target = Math.min(current + qty, Math.min(MAX_QUANTITY, p.getStock()));
        if (target <= current) {
            return "Your cart already has as many of \"" + p.getName() + "\" as you can order";
        }
        if (existing == null && items.countByUser(user) >= MAX_LINES) {
            return "Your cart is full";
        }
        save(user, p, existing, target);
        return null;
    }

    private void save(User user, Product p, CartItem existing, int quantity) {
        CartItem c = existing;
        if (c == null) {
            c = new CartItem();
            c.setUser(user);
            c.setProduct(p);
        }
        c.setQuantity(quantity);
        try {
            items.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Your cart changed at the same time. Please try again.");
        }
    }

    static CartView toView(List<CartItem> cart) {
        List<CartLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        int count = 0;
        boolean allAvailable = true;
        for (CartItem c : cart) {
            Product p = c.getProduct();
            BigDecimal lineTotal = lineTotal(p.getPrice(), c.getQuantity());
            boolean available = p.isActive() && p.getStock() >= c.getQuantity();
            allAvailable &= available;
            subtotal = subtotal.add(lineTotal);
            count += c.getQuantity();
            lines.add(new CartLine(p.getId(), p.getName(), p.getCategory().name(), p.getPetType().name(),
                    p.getPackSizeLabel(), UploadUrls.current(p.getImageUrl()), p.getPrice(), c.getQuantity(), lineTotal, p.getStock(),
                    p.isActive(), available));
        }
        return new CartView(lines, count, subtotal, subtotal, CURRENCY, ShopOrder.PAYMENT_COD,
                !lines.isEmpty() && allAvailable);
    }

    // ===== IMPORTANT: money, price times quantity =====
    static BigDecimal lineTotal(BigDecimal price, int quantity) {
        return price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }
}
