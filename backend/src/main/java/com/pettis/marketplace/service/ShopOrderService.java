// Places orders, works out the total and keeps stock correct.
// Feature: Marketplace.
package com.pettis.marketplace.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.ShopRateLimiter;
import com.pettis.common.ratelimit.ShopRateLimiter.Action;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.marketplace.model.CartItem;
import com.pettis.marketplace.model.OrderLine;
import com.pettis.marketplace.model.OrderStatus;
import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ShopOrder;
import com.pettis.marketplace.repository.CartItemRepository;
import com.pettis.marketplace.repository.ProductRepository;
import com.pettis.marketplace.repository.ShopOrderRepository;
import com.pettis.notifications.model.NotificationType;
import com.pettis.refill.service.RefillPlanService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marketplace orders (Module 3, Anik). Checkout turns the cart into an order in one transaction: every line's stock
 * is decremented with a conditional update, so two buyers can never both take the last pack (409 and a full rollback
 * instead). Cash on Delivery only. An order is visible only to its buyer; to anyone else it is a 404.
 * <p>
 * There is no seller UI: the advance endpoint (PLACED to CONFIRMED to DELIVERED) exists only when
 * app.seed.enabled=true, for demos. Delivery updates the buyer's Smart Refill plans in the same transaction.
 */
@Service
public class ShopOrderService {

    private static final Logger log = LoggerFactory.getLogger(ShopOrderService.class);

    public static final String NOT_FOUND = "Order not found";
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 50;
    private static final Pattern PHONE = Pattern.compile("[0-9+()\\-\\s]+");

    private final ShopOrderRepository orders;
    private final CartItemRepository cartItems;
    private final ProductRepository products;
    private final RefillPlanService refills;
    private final NotificationCenter notifications;
    private final ShopRateLimiter limiter;
    private final boolean devAdvanceEnabled;

    public ShopOrderService(ShopOrderRepository orders, CartItemRepository cartItems, ProductRepository products,
                            RefillPlanService refills, NotificationCenter notifications, ShopRateLimiter limiter,
                            @Value("${app.seed.enabled:false}") boolean devAdvanceEnabled) {
        this.orders = orders;
        this.cartItems = cartItems;
        this.products = products;
        this.refills = refills;
        this.notifications = notifications;
        this.limiter = limiter;
        this.devAdvanceEnabled = devAdvanceEnabled;
    }

    // ===== IMPORTANT: money, prices come from the database and never from the browser =====
    @Transactional
    public OrderView place(User user, PlaceOrderRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String name = trim(req.deliveryName());
        if (name == null || name.length() < 2 || name.length() > 100) {
            problems.put("deliveryName", "Enter the receiver's name (2 to 100 characters)");
        }
        String phone = trim(req.deliveryPhone());
        if (phone == null || phone.length() < 6 || phone.length() > 20) {
            problems.put("deliveryPhone", "Phone must be 6 to 20 characters");
        } else if (!PHONE.matcher(phone).matches()) {
            problems.put("deliveryPhone", "Phone may contain only digits, spaces, +, - and brackets");
        }
        String address = trim(req.deliveryAddress());
        if (address == null || address.length() < 10 || address.length() > 250) {
            problems.put("deliveryAddress", "Address must be 10 to 250 characters");
        }
        String city = trim(req.city());
        if (city == null || city.length() < 2 || city.length() > 60) {
            problems.put("city", "Enter a city (2 to 60 characters)");
        }
        String note = trim(req.note());
        if (note != null && note.length() > 300) {
            problems.put("note", "Note must be at most 300 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        List<CartItem> cart = cartItems.findForUser(user);
        if (cart.isEmpty()) {
            throw new CareFieldException("cart", "Your cart is empty. Add products before placing an order.");
        }
        for (CartItem c : cart) {
            if (!c.getProduct().isActive()) {
                throw new ApiException(HttpStatus.CONFLICT, "\"" + c.getProduct().getName()
                        + "\" is no longer available. Remove it from your cart to continue.");
            }
        }

        ShopOrder o = new ShopOrder();
        o.setUser(user);
        o.setStatus(OrderStatus.PLACED);
        o.setDeliveryName(name);
        o.setDeliveryPhone(phone);
        o.setDeliveryAddress(address);
        o.setCity(city);
        o.setNote(note);
        o.setPaymentMethod(ShopOrder.PAYMENT_COD);
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (CartItem c : cart) {
            Product p = c.getProduct();
            if (products.decrementStock(p.getId(), c.getQuantity()) != 1) {
                // The exception rolls back every decrement made so far
                throw new ApiException(HttpStatus.CONFLICT, "Sorry, \"" + p.getName()
                        + "\" is out of stock or has fewer than " + c.getQuantity()
                        + " left. Update your cart and try again.");
            }
            OrderLine line = new OrderLine();
            line.setOrder(o);
            line.setProductId(p.getId());
            line.setProductName(p.getName());
            line.setUnitPrice(p.getPrice().setScale(2, RoundingMode.HALF_UP));
            line.setQuantity(c.getQuantity());
            line.setLineTotal(CartService.lineTotal(p.getPrice(), c.getQuantity()));
            o.getLines().add(line);
            total = total.add(line.getLineTotal());
        }
        o.setTotalAmount(total);
        // Last: a refused order (and the rollback above) never uses quota
        limiter.check(Action.ORDER_PLACE, user.getId());

        o = orders.saveAndFlush(o);
        cartItems.deleteAllInBatch(cart);
        return toView(o);
    }

    @Transactional(readOnly = true)
    public OrderPage list(User user, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Page<ShopOrder> found = orders.findForUser(user, PageRequest.of(p, n));
        return new OrderPage(found.getContent().stream().map(this::toView).toList(), p, n, found.getTotalElements(),
                found.getTotalPages());
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    @Transactional(readOnly = true)
    public OrderView get(User user, Long id) {
        return toView(orders.findByIdAndUser(id, user).orElseThrow(() -> ApiException.notFound(NOT_FOUND)));
    }

    /** Only while PLACED; the stock of every line is put back in the same transaction. */
    @Transactional
    public OrderView cancel(User user, Long id) {
        ShopOrder o = orders.findMineForUpdate(id, user).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (o.getStatus() != OrderStatus.PLACED) {
            throw ApiException.badRequest("Only an order that has not been confirmed yet can be cancelled");
        }
        for (OrderLine line : o.getLines()) {
            products.restoreStock(line.getProductId(), line.getQuantity());
        }
        o.setStatus(OrderStatus.CANCELLED);
        return toView(orders.saveAndFlush(o));
    }

    /** Development only (app.seed.enabled=true, otherwise 404): PLACED to CONFIRMED to DELIVERED. */
    @Transactional
    public OrderView advance(User user, Long id) {
        if (!devAdvanceEnabled) {
            throw ApiException.notFound("Not found");
        }
        ShopOrder o = orders.findMineForUpdate(id, user).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        Instant now = Instant.now();
        String title;
        String body;
        switch (o.getStatus()) {
            case PLACED -> {
                o.setStatus(OrderStatus.CONFIRMED);
                title = "Order #" + o.getId() + " confirmed";
                body = "Your order is confirmed and is being packed. Pay cash on delivery.";
            }
            case CONFIRMED -> {
                o.setStatus(OrderStatus.DELIVERED);
                o.setDeliveredAt(now);
                title = "Order #" + o.getId() + " delivered";
                body = "Your order was delivered. Any matching refill plans have been updated.";
            }
            default -> throw ApiException.badRequest("Only placed or confirmed orders can move forward");
        }
        o = orders.saveAndFlush(o);
        if (o.getStatus() == OrderStatus.DELIVERED) {
            refills.onOrderDelivered(user, o, now);
        }
        String link = "/orders/" + o.getId();
        try {
            notifications.notify(user, NotificationType.ORDER_UPDATE, title, body, link);
        } catch (Exception e) {
            log.warn("Order notification failed: {}", e.getMessage());
        }
        return toView(o);
    }

    private OrderView toView(ShopOrder o) {
        List<OrderLineView> lines = o.getLines().stream()
                .map(l -> new OrderLineView(l.getId(), l.getProductId(), l.getProductName(), l.getUnitPrice(),
                        l.getQuantity(), l.getLineTotal()))
                .toList();
        int count = lines.stream().mapToInt(OrderLineView::quantity).sum();
        OrderStatus st = o.getStatus();
        return new OrderView(o.getId(), st.name(), o.getDeliveryName(), o.getDeliveryPhone(), o.getDeliveryAddress(),
                o.getCity(), o.getNote(), o.getTotalAmount(), CartService.CURRENCY, o.getPaymentMethod(), count, lines,
                o.getCreatedAt(), o.getUpdatedAt(), o.getDeliveredAt(), st == OrderStatus.PLACED,
                devAdvanceEnabled && (st == OrderStatus.PLACED || st == OrderStatus.CONFIRMED));
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
