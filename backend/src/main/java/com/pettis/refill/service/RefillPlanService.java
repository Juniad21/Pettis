// Refill plans; only the owner can see or change them.
// Feature: Smart Refill.
package com.pettis.refill.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.ShopRateLimiter;
import com.pettis.common.ratelimit.ShopRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.marketplace.model.OrderLine;
import com.pettis.marketplace.model.Product;
import com.pettis.marketplace.model.ShopOrder;
import com.pettis.marketplace.repository.ProductRepository;
import com.pettis.marketplace.service.CartService;
import com.pettis.marketplace.service.ProductCatalogService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.refill.model.RefillHistory;
import com.pettis.refill.model.RefillMode;
import com.pettis.refill.model.RefillPlan;
import com.pettis.refill.model.RefillStatus;
import com.pettis.refill.repository.RefillHistoryRepository;
import com.pettis.refill.repository.RefillPlanRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Smart Refill plans (Module 3, Anik): products an owner buys again and again. Plans never create orders: a reorder
 * fills the cart and the owner finishes through the normal checkout. When an order is delivered, matching ACTIVE
 * plans record the delivery, SMART plans relearn their interval (see RefillMath), and the next due date moves on.
 * A plan is visible only to its owner; to anyone else it is a 404. The rate limit is checked last.
 */
@Service
public class RefillPlanService {

    public static final String NOT_FOUND = "Refill plan not found";
    public static final int MAX_PLANS = 20;
    public static final int MAX_BULK = 20;
    public static final int MAX_QUANTITY = 10;
    public static final int MAX_REMIND = 14;
    public static final int DEFAULT_REMIND = 3;
    /** History rows kept per plan: enough for the last MAX_GAPS gaps. */
    private static final int HISTORY_KEPT = RefillMath.MAX_GAPS + 1;
    private static final BigDecimal MAX_DAILY_USAGE = new BigDecimal("1000");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private final RefillPlanRepository plans;
    private final RefillHistoryRepository history;
    private final ProductRepository products;
    private final PetRepository pets;
    private final CartService cart;
    private final NotificationCenter notifications;
    private final ShopRateLimiter limiter;

    public RefillPlanService(RefillPlanRepository plans, RefillHistoryRepository history, ProductRepository products,
                             PetRepository pets, CartService cart, NotificationCenter notifications,
                             ShopRateLimiter limiter) {
        this.plans = plans;
        this.history = history;
        this.products = products;
        this.pets = pets;
        this.cart = cart;
        this.notifications = notifications;
        this.limiter = limiter;
    }

    private record Input(int quantity, RefillMode mode, Integer intervalDays, BigDecimal dailyUsage,
                         int remindDaysBefore) {}

    // ---------- create, list, edit, pause, resume, delete ----------

    @Transactional
    public RefillPlanView create(User user, RefillPlanRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Input in = validate(req, true);
        Product product = products.findById(req.productId())
                .orElseThrow(() -> ApiException.notFound(ProductCatalogService.NOT_FOUND));
        if (!product.isActive()) {
            throw new CareFieldException("productId", "This product is no longer available");
        }
        Pet pet = resolvePet(user, req.petId());
        Long petId = pet == null ? null : pet.getId();
        rejectDuplicate(user, product, petId, null);
        if (plans.countByUser(user) >= MAX_PLANS) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You can have at most " + MAX_PLANS + " refill plans. Delete one first.");
        }
        limiter.check(Action.REFILL_PLAN, user.getId());

        LocalDate today = RefillMath.today();
        RefillPlan plan = new RefillPlan();
        plan.setUser(user);
        plan.setProduct(product);
        plan.setPetId(petId);
        plan.setStatus(RefillStatus.ACTIVE);
        apply(plan, in, List.of());
        plan.setNextDueDate(RefillMath.nextDueDate(today, plan.getIntervalDays()));
        plan = saveUnique(plan);
        return toView(plan, pet, 0, today);
    }

    /** status: ALL (default), ACTIVE, PAUSED, or a due state (OVERDUE, DUE_SOON, ON_TRACK). */
    @Transactional(readOnly = true)
    public List<RefillPlanView> list(User user, String status) {
        String filter = status == null || status.isBlank() ? "ALL" : status.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ALL", "ACTIVE", RefillMath.PAUSED, RefillMath.OVERDUE, RefillMath.DUE_SOON, RefillMath.ON_TRACK)
                .contains(filter)) {
            throw new CareFieldException("status", "Status must be ACTIVE, PAUSED, OVERDUE, DUE_SOON or ON_TRACK");
        }
        List<RefillPlanView> views = toViews(user, plans.findForUser(user), RefillMath.today());
        return switch (filter) {
            case "ALL" -> views;
            case "ACTIVE" -> views.stream().filter(v -> v.status().equals(RefillStatus.ACTIVE.name())).toList();
            default -> views.stream().filter(v -> v.dueState().equals(filter)).toList();
        };
    }

    @Transactional
    public RefillPlanView update(User user, Long id, RefillPlanRequest req) {
        RefillPlan plan = loadMine(user, id);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Input in = validate(req, false);
        if (req.productId() != null && !req.productId().equals(plan.getProduct().getId())) {
            throw new CareFieldException("productId",
                    "The product of a plan cannot be changed. Create a new plan instead.");
        }
        Pet pet = resolvePet(user, req.petId());
        Long petId = pet == null ? null : pet.getId();
        rejectDuplicate(user, plan.getProduct(), petId, plan.getId());
        plan.setPetId(petId);
        apply(plan, in, gapsOf(plan));
        Instant base = plan.getLastOrderedAt() != null ? plan.getLastOrderedAt() : plan.getCreatedAt();
        plan.setNextDueDate(RefillMath.nextDueDate(RefillMath.dateOf(base), plan.getIntervalDays()));
        plan = saveUnique(plan);
        return toView(plan, pet, historyCount(plan), RefillMath.today());
    }

    @Transactional
    public RefillPlanView pause(User user, Long id) {
        RefillPlan plan = loadMine(user, id);
        if (plan.getStatus() != RefillStatus.PAUSED) {
            plan.setStatus(RefillStatus.PAUSED);
            plan = plans.saveAndFlush(plan);
        }
        return toView(plan, petOf(user, plan.getPetId()), historyCount(plan), RefillMath.today());
    }

    /** Resuming starts a fresh cycle: the next due date is counted from today. */
    @Transactional
    public RefillPlanView resume(User user, Long id) {
        RefillPlan plan = loadMine(user, id);
        LocalDate today = RefillMath.today();
        if (plan.getStatus() != RefillStatus.ACTIVE) {
            plan.setStatus(RefillStatus.ACTIVE);
            plan.setNextDueDate(RefillMath.nextDueDate(today, plan.getIntervalDays()));
            plan = plans.saveAndFlush(plan);
        }
        return toView(plan, petOf(user, plan.getPetId()), historyCount(plan), today);
    }

    @Transactional
    public void delete(User user, Long id) {
        plans.delete(loadMine(user, id));
        plans.flush();
    }

    // ---------- reorder into the cart ----------

    @Transactional
    public CartView reorder(User user, Long id) {
        RefillPlan plan = loadMine(user, id);
        String problem = cart.addUpTo(user, plan.getProduct(), plan.getQuantity());
        if (problem != null) {
            throw new ApiException(HttpStatus.CONFLICT, problem);
        }
        return cart.view(user);
    }

    /** Adds every plan it can to the cart; the ones that cannot be added are listed with the reason. */
    @Transactional
    public BulkReorderResult bulkReorder(User user, BulkReorderRequest req) {
        if (req == null || req.planIds() == null) {
            throw new CareFieldException("planIds", "Choose at least one plan");
        }
        Set<Long> ids = new LinkedHashSet<>(req.planIds());
        ids.remove(null);
        if (ids.isEmpty()) {
            throw new CareFieldException("planIds", "Choose at least one plan");
        }
        if (ids.size() > MAX_BULK) {
            throw new CareFieldException("planIds", "You can reorder at most " + MAX_BULK + " plans at once");
        }
        Map<Long, RefillPlan> found = plans.findMineIn(user, ids).stream()
                .collect(Collectors.toMap(RefillPlan::getId, Function.identity()));
        if (found.size() != ids.size()) {
            throw ApiException.notFound(NOT_FOUND);
        }
        int added = 0;
        List<SkippedRefill> skipped = new ArrayList<>();
        for (Long planId : ids) {
            RefillPlan plan = found.get(planId);
            String problem = cart.addUpTo(user, plan.getProduct(), plan.getQuantity());
            if (problem == null) {
                added++;
            } else {
                skipped.add(new SkippedRefill(planId, plan.getProduct().getName(), problem));
            }
        }
        return new BulkReorderResult(cart.view(user), added, skipped);
    }

    // ---------- called by orders and the reminder job ----------

    /**
     * An order was delivered: every ACTIVE plan of the buyer for one of its products records the delivery, SMART
     * plans relearn their interval, and the next due date counts from the delivery. Same transaction as the order.
     */
    @Transactional
    public void onOrderDelivered(User user, ShopOrder order, Instant deliveredAt) {
        Set<Long> productIds = order.getLines().stream().map(OrderLine::getProductId).collect(Collectors.toSet());
        if (productIds.isEmpty()) {
            return;
        }
        for (RefillPlan plan : plans.findForProducts(user, RefillStatus.ACTIVE, productIds)) {
            if (history.existsByPlanAndOrderId(plan, order.getId())) {
                continue;
            }
            RefillHistory h = new RefillHistory();
            h.setPlan(plan);
            h.setOrderId(order.getId());
            h.setDeliveredAt(deliveredAt);
            history.saveAndFlush(h);
            List<RefillHistory> rows = history.findByPlanOrderByDeliveredAtAscIdAsc(plan);
            if (rows.size() > HISTORY_KEPT) {
                history.deleteAllInBatch(new ArrayList<>(rows.subList(0, rows.size() - HISTORY_KEPT)));
                rows = rows.subList(rows.size() - HISTORY_KEPT, rows.size());
            }
            plan.setLastOrderedAt(deliveredAt);
            if (plan.getMode() == RefillMode.SMART) {
                List<Integer> gaps = RefillMath.gapsInDays(
                        rows.stream().map(r -> RefillMath.dateOf(r.getDeliveredAt())).toList());
                plan.setIntervalDays(RefillMath.resolveInterval(RefillMode.SMART, plan.getIntervalDays(),
                        plan.getProduct().getPackUnits(), plan.getQuantity(), plan.getDailyUsage(), gaps));
            }
            plan.setNextDueDate(RefillMath.nextDueDate(RefillMath.dateOf(deliveredAt), plan.getIntervalDays()));
            plans.saveAndFlush(plan);
        }
    }

    /**
     * Sends the one REFILL_DUE reminder of this cycle if it is due. A failed notification throws, so the plan is
     * not marked and the next run tries again.
     */
    @Transactional
    public boolean remindIfDue(Long planId, LocalDate today) {
        RefillPlan plan = plans.findWithUser(planId).orElse(null);
        if (plan == null || plan.getStatus() != RefillStatus.ACTIVE || plan.getNextDueDate() == null
                || !RefillMath.reminderDue(plan.getNextDueDate(), plan.getRemindDaysBefore(),
                plan.getLastReminderForDate(), today)) {
            return false;
        }
        LocalDate due = plan.getNextDueDate();
        String when = due.isBefore(today) ? "was due on " + DAY.format(due)
                : due.equals(today) ? "is due today" : "is due on " + DAY.format(due);
        notifications.notify(plan.getUser(), NotificationType.REFILL_DUE,
                "Time to reorder " + plan.getProduct().getName(),
                "Your refill " + when + ". Add it to your cart in one tap.", "/refills");
        plan.setLastReminderForDate(due);
        plans.saveAndFlush(plan);
        return true;
    }

    // ---------- helpers ----------

    private Input validate(RefillPlanRequest req, boolean creating) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (creating && req.productId() == null) {
            problems.put("productId", "Choose a product");
        }
        if (req.quantity() == null || req.quantity() < 1 || req.quantity() > MAX_QUANTITY) {
            problems.put("quantity", "Quantity must be between 1 and " + MAX_QUANTITY + " packs");
        }
        RefillMode mode = null;
        if (req.mode() == null || req.mode().isBlank()) {
            problems.put("mode", "Choose fixed or smart");
        } else {
            try {
                mode = RefillMode.valueOf(req.mode().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("mode", "Mode must be FIXED or SMART");
            }
        }
        Integer interval = req.intervalDays();
        if (interval != null && (interval < RefillMath.MIN_INTERVAL || interval > RefillMath.MAX_INTERVAL)) {
            problems.put("intervalDays", "Interval must be between " + RefillMath.MIN_INTERVAL + " and "
                    + RefillMath.MAX_INTERVAL + " days");
        }
        BigDecimal usage = req.dailyUsage();
        if (usage != null) {
            if (usage.signum() <= 0) {
                problems.put("dailyUsage", "Daily usage must be more than 0");
            } else if (usage.compareTo(MAX_DAILY_USAGE) > 0) {
                problems.put("dailyUsage", "Daily usage must be at most " + MAX_DAILY_USAGE.toPlainString());
            } else {
                usage = usage.setScale(2, RoundingMode.HALF_UP);
                if (usage.signum() <= 0) {
                    problems.put("dailyUsage", "Daily usage must be at least 0.01");
                }
            }
        }
        if (mode == RefillMode.FIXED && interval == null && !problems.containsKey("intervalDays")) {
            problems.put("intervalDays", "Enter how often to refill (" + RefillMath.MIN_INTERVAL + " to "
                    + RefillMath.MAX_INTERVAL + " days)");
        }
        if (mode == RefillMode.SMART && usage == null && interval == null && !problems.containsKey("dailyUsage")) {
            problems.put("dailyUsage", "Enter how many units your pet uses per day");
        }
        int remind = req.remindDaysBefore() == null ? DEFAULT_REMIND : req.remindDaysBefore();
        if (remind < 0 || remind > MAX_REMIND) {
            problems.put("remindDaysBefore", "Reminder must be 0 to " + MAX_REMIND + " days before");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        return new Input(req.quantity(), mode, interval, usage, remind);
    }

    /** Copies the input onto the plan (its product must be set) and computes its interval. */
    private static void apply(RefillPlan plan, Input in, List<Integer> gaps) {
        plan.setQuantity(in.quantity());
        plan.setMode(in.mode());
        plan.setDailyUsage(in.mode() == RefillMode.SMART ? in.dailyUsage() : null);
        plan.setRemindDaysBefore(in.remindDaysBefore());
        Integer typed = in.intervalDays() != null ? in.intervalDays()
                : plan.getIntervalDays() > 0 ? Integer.valueOf(plan.getIntervalDays()) : null;
        plan.setIntervalDays(RefillMath.resolveInterval(in.mode(), typed, plan.getProduct().getPackUnits(),
                in.quantity(), in.dailyUsage(), gaps));
    }

    /** No two plans for the same product and pet (an ACTIVE duplicate, or a PAUSED one to resume instead). */
    private void rejectDuplicate(User user, Product product, Long petId, Long exceptPlanId) {
        RefillPlan other = (petId == null
                ? plans.findFirstByUserAndProductAndPetIdIsNull(user, product)
                : plans.findFirstByUserAndProductAndPetId(user, product, petId)).orElse(null);
        if (other == null || other.getId().equals(exceptPlanId)) {
            return;
        }
        String forWhat = "this product" + (petId == null ? "" : " and pet");
        throw new ApiException(HttpStatus.CONFLICT, other.getStatus() == RefillStatus.ACTIVE
                ? "You already have an active refill plan for " + forWhat
                : "You already have a paused refill plan for " + forWhat + ". Resume it instead.");
    }

    private RefillPlan saveUnique(RefillPlan plan) {
        try {
            return plans.saveAndFlush(plan);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have a refill plan for this product and pet");
        }
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    private RefillPlan loadMine(User user, Long id) {
        return plans.findMine(id, user).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    private Pet resolvePet(User user, Long petId) {
        if (petId == null) {
            return null;
        }
        return pets.findByIdAndOwner(petId, user).orElseThrow(() -> ApiException.notFound("Pet not found"));
    }

    /** The pet if it still exists and is the caller's; a removed pet simply shows as none. */
    private Pet petOf(User user, Long petId) {
        return petId == null ? null : pets.findByIdAndOwner(petId, user).orElse(null);
    }

    private List<Integer> gapsOf(RefillPlan plan) {
        return RefillMath.gapsInDays(history.findByPlanOrderByDeliveredAtAscIdAsc(plan).stream()
                .map(h -> RefillMath.dateOf(h.getDeliveredAt())).toList());
    }

    private int historyCount(RefillPlan plan) {
        return countsFor(List.of(plan.getId())).getOrDefault(plan.getId(), 0);
    }

    private Map<Long, Integer> countsFor(Collection<Long> planIds) {
        Map<Long, Integer> counts = new HashMap<>();
        if (planIds.isEmpty()) {
            return counts;
        }
        for (Object[] row : history.countByPlanIds(planIds)) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
        }
        return counts;
    }

    private List<RefillPlanView> toViews(User user, List<RefillPlan> list, LocalDate today) {
        Set<Long> petIds = list.stream().map(RefillPlan::getPetId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Pet> petMap = petIds.isEmpty() ? Map.of() : pets.findAllById(petIds).stream()
                .filter(p -> p.getOwner().getId().equals(user.getId()))
                .collect(Collectors.toMap(Pet::getId, Function.identity()));
        Map<Long, Integer> counts = countsFor(list.stream().map(RefillPlan::getId).toList());
        return list.stream()
                .map(p -> toView(p, p.getPetId() == null ? null : petMap.get(p.getPetId()),
                        counts.getOrDefault(p.getId(), 0), today))
                .toList();
    }

    private static RefillPlanView toView(RefillPlan p, Pet pet, int deliveries, LocalDate today) {
        RefillPetBrief petBrief = pet == null ? null
                : new RefillPetBrief(pet.getId(), pet.getName(), pet.getSpecies(),
                        UploadUrls.current(pet.getPhotoUrl()));
        return new RefillPlanView(p.getId(), ProductCatalogService.toCard(p.getProduct()), petBrief, p.getQuantity(),
                p.getMode().name(), p.getIntervalDays(), p.getDailyUsage(), p.getStatus().name(),
                RefillMath.dueState(p.getStatus(), p.getNextDueDate(), p.getRemindDaysBefore(), today),
                p.getRemindDaysBefore(), p.getLastOrderedAt(), p.getNextDueDate(),
                ChronoUnit.DAYS.between(today, p.getNextDueDate()), deliveries, p.getCreatedAt());
    }
}
