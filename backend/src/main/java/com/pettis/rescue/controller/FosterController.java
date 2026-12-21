// Foster requests and offers.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.controller;

import com.pettis.auth.model.User;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.service.FosterService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Foster care requests and volunteer offers (Module 3). */
@RestController
@RequestMapping("/api/foster")
public class FosterController {

    private final FosterService foster;

    public FosterController(FosterService foster) {
        this.foster = foster;
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public FosterView create(@AuthenticationPrincipal User user, @RequestBody FosterForm req) {
        return foster.create(user, req);
    }

    @GetMapping("/board")
    public Paged<FosterView> board(@AuthenticationPrincipal User user,
                                   @RequestParam(required = false) String species,
                                   @RequestParam(required = false) String city,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer size) {
        return foster.board(user, species, city, page, size);
    }

    @GetMapping("/requests/mine")
    public Paged<FosterView> mine(@AuthenticationPrincipal User user,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        return foster.mine(user, page, size);
    }

    @GetMapping("/requests/{id}")
    public FosterView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.get(user, id);
    }

    @PostMapping("/requests/{id}/offer")
    @ResponseStatus(HttpStatus.CREATED)
    public FosterOfferView offer(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @RequestBody(required = false) FosterOfferForm req) {
        return foster.offer(user, id, req);
    }

    @PatchMapping("/offers/{id}/accept")
    public FosterView accept(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.accept(user, id);
    }

    @PatchMapping("/offers/{id}/decline")
    public FosterOfferView decline(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.decline(user, id);
    }

    @PatchMapping("/offers/{id}/withdraw")
    public FosterOfferView withdraw(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.withdraw(user, id);
    }

    @PatchMapping("/requests/{id}/complete")
    public FosterView complete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.complete(user, id);
    }

    @PatchMapping("/requests/{id}/cancel")
    public FosterView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return foster.cancel(user, id);
    }
}
