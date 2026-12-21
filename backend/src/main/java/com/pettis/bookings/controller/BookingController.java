// Book a service and follow the booking.
// Feature: Services and Bookings.
package com.pettis.bookings.controller;

import com.pettis.auth.model.User;
import com.pettis.bookings.dto.ServiceDtos.*;
import com.pettis.bookings.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Service bookings. Owner actions (request, cancel, review) and provider actions (confirm, decline, complete) share
 * this controller; the service checks the account type and that the caller is the booking's owner or provider (404
 * for anyone else).
 */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookings;

    public BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingView create(@AuthenticationPrincipal User user, @RequestBody CreateBookingRequest req) {
        return bookings.create(user, req);
    }

    /** An owner sees their bookings, a provider the ones addressed to them. */
    @GetMapping
    public BookingPage list(@AuthenticationPrincipal User user,
                            @RequestParam(required = false) String status,
                            @RequestParam(required = false) Integer page,
                            @RequestParam(required = false) Integer size) {
        return bookings.list(user, status, page, size);
    }

    @GetMapping("/{id}")
    public BookingView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return bookings.get(user, id);
    }

    @PatchMapping("/{id}/cancel")
    public BookingView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return bookings.cancel(user, id);
    }

    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingView review(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @RequestBody ReviewRequest req) {
        return bookings.review(user, id, req);
    }

    @PatchMapping("/{id}/confirm")
    public BookingView confirm(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestBody(required = false) ConfirmBookingRequest req) {
        return bookings.confirm(user, id, req);
    }

    @PatchMapping("/{id}/decline")
    public BookingView decline(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestBody(required = false) DeclineBookingRequest req) {
        return bookings.decline(user, id, req);
    }

    @PatchMapping("/{id}/complete")
    public BookingView complete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return bookings.complete(user, id);
    }
}
