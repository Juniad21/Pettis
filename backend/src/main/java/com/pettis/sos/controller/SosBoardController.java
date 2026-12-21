// The community SOS board and help offers.
// Feature: Emergency SOS.
package com.pettis.sos.controller;

import com.pettis.auth.model.User;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.sos.dto.SosBoardDtos.*;
import com.pettis.sos.dto.SosDtos.SosResponse;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.service.SosBoardService;
import com.pettis.sos.service.SosService.InvalidSosException;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Community SOS board and help offers (Module 2, Moinuddin). Same base path as SosController; the literal paths
 * (/board, /my-offers) win over SosController's /{id}. Login required (anyRequest().authenticated()).
 */
@RestController
@RequestMapping("/api/sos")
public class SosBoardController {

    private final SosBoardService board;

    public SosBoardController(SosBoardService board) {
        this.board = board;
    }

    /** Other users' OPEN (under 48 hours) and ACKNOWLEDGED requests, most urgent first. All filters optional. */
    @GetMapping("/board")
    public SosBoardPage list(@AuthenticationPrincipal User user,
                             @RequestParam(required = false) SosAssistanceType type,
                             @RequestParam(required = false) SosUrgency urgency,
                             @RequestParam(required = false) SosStatus status,
                             @RequestParam(required = false) String q,
                             @RequestParam(required = false) Integer page,
                             @RequestParam(required = false) Integer size) {
        return board.board(user, type, urgency, status, q, page, size);
    }

    @GetMapping("/board/{id}")
    public SosBoardDetail detail(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return board.detail(user, id);
    }

    @GetMapping("/my-offers")
    public List<MyOfferItem> myOffers(@AuthenticationPrincipal User user) {
        return board.myOffers(user);
    }

    @PostMapping("/{id}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public MyOfferItem offer(@AuthenticationPrincipal User user, @PathVariable Long id,
                             @Valid @RequestBody(required = false) CreateOfferRequest req) {
        return board.offer(user, id, req);
    }

    /** Withdraws the caller's own PENDING offer and returns it. */
    @DeleteMapping("/{id}/offers/{offerId}")
    public SosOfferView withdraw(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @PathVariable Long offerId) {
        return board.withdraw(user, id, offerId);
    }

    /** Owner only. Returns the owner's view of the request. */
    @PostMapping("/{id}/offers/{offerId}/accept")
    public SosResponse accept(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @PathVariable Long offerId) {
        return board.accept(user, id, offerId);
    }

    /** Owner only, after RESOLVED. */
    @PatchMapping("/{id}/thank-you")
    public SosResponse thankYou(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @Valid @RequestBody ThankYouRequest req) {
        return board.thankYou(user, id, req);
    }

    // Controller-local handlers (same as SosController): keep the global {message, fieldErrors} body.

    @ExceptionHandler(InvalidSosException.class)
    public ResponseEntity<ApiError> handleInvalid(InvalidSosException ex) {
        return ResponseEntity.badRequest().body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }

    /** e.g. ?urgency=FOO or a non-numeric id: a 400 instead of the generic 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleBadParam(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(new ApiError("Invalid value for '" + ex.getName() + "'", Map.of()));
    }
}
