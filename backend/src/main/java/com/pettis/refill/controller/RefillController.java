// Refill plans for food and other supplies.
// Feature: Smart Refill.
package com.pettis.refill.controller;

import com.pettis.auth.model.User;
import com.pettis.marketplace.dto.ShopDtos.*;
import com.pettis.refill.service.RefillPlanService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Smart Refill plans (Module 3, Anik). Every plan is the caller's own (404 for anyone else's). Reorders only fill the
 * cart; the owner finishes through the normal checkout.
 */
@RestController
@RequestMapping("/api/shop/refills")
public class RefillController {

    private final RefillPlanService refills;

    public RefillController(RefillPlanService refills) {
        this.refills = refills;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RefillPlanView create(@AuthenticationPrincipal User user,
                                 @RequestBody(required = false) RefillPlanRequest req) {
        return refills.create(user, req);
    }

    @GetMapping
    public List<RefillPlanView> list(@AuthenticationPrincipal User user,
                                     @RequestParam(required = false) String status) {
        return refills.list(user, status);
    }

    @PutMapping("/{id}")
    public RefillPlanView update(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @RequestBody(required = false) RefillPlanRequest req) {
        return refills.update(user, id, req);
    }

    @PatchMapping("/{id}/pause")
    public RefillPlanView pause(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return refills.pause(user, id);
    }

    @PatchMapping("/{id}/resume")
    public RefillPlanView resume(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return refills.resume(user, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        refills.delete(user, id);
    }

    @PostMapping("/{id}/reorder")
    public CartView reorder(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return refills.reorder(user, id);
    }

    @PostMapping("/bulk-reorder")
    public BulkReorderResult bulkReorder(@AuthenticationPrincipal User user,
                                         @RequestBody(required = false) BulkReorderRequest req) {
        return refills.bulkReorder(user, req);
    }
}
