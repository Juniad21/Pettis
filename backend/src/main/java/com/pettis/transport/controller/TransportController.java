// Ask for a ride and accept ride requests.
// Feature: Pet Transport.
package com.pettis.transport.controller;

import com.pettis.auth.model.User;
import com.pettis.transport.dto.TransportDtos.*;
import com.pettis.transport.service.TransportService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Pet transportation. Owners post and manage requests; TRANSPORT providers use the board and accept jobs. The
 * service checks the account type and that the caller is the owner or the accepting provider (404 otherwise).
 */
@RestController
@RequestMapping("/api/transport")
public class TransportController {

    private final TransportService transport;

    public TransportController(TransportService transport) {
        this.transport = transport;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransportView create(@AuthenticationPrincipal User user, @RequestBody CreateTransportRequest req) {
        return transport.create(user, req);
    }

    @GetMapping("/mine")
    public TransportPage mine(@AuthenticationPrincipal User user,
                              @RequestParam(required = false) String status,
                              @RequestParam(required = false) Integer page,
                              @RequestParam(required = false) Integer size) {
        return transport.mine(user, status, page, size);
    }

    /** Open requests for TRANSPORT providers, without the owner's phone. */
    @GetMapping("/board")
    public BoardPage board(@AuthenticationPrincipal User user,
                           @RequestParam(required = false) String city,
                           @RequestParam(required = false) Integer page,
                           @RequestParam(required = false) Integer size) {
        return transport.board(user, city, page, size);
    }

    /** The calling TRANSPORT provider's accepted jobs, with the owners' phones. */
    @GetMapping("/accepted")
    public TransportPage accepted(@AuthenticationPrincipal User user,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        return transport.accepted(user, page, size);
    }

    @GetMapping("/{id}")
    public TransportView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return transport.get(user, id);
    }

    @PatchMapping("/{id}/cancel")
    public TransportView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return transport.cancel(user, id);
    }

    @PatchMapping("/{id}/complete")
    public TransportView complete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return transport.complete(user, id);
    }

    @PatchMapping("/{id}/accept")
    public TransportView accept(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @RequestBody AcceptTransportRequest req) {
        return transport.accept(user, id, req);
    }
}
