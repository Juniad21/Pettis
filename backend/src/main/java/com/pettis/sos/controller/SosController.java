// An owner's own SOS requests.
// Feature: Emergency SOS.
package com.pettis.sos.controller;

import com.pettis.auth.model.User;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.sos.dto.SosDtos.*;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.service.SosService;
import com.pettis.sos.service.SosService.InvalidSosException;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Emergency SOS requests (Module 2, Moinuddin). Login required (covered by anyRequest().authenticated()). */
@RestController
@RequestMapping("/api/sos")
public class SosController {

    private final SosService sos;

    public SosController(SosService sos) {
        this.sos = sos;
    }

    /** Newest first. ?status=OPEN|ACKNOWLEDGED|RESOLVED|CANCELLED is optional. */
    @GetMapping
    public List<SosResponse> list(@AuthenticationPrincipal User user,
                                  @RequestParam(required = false) SosStatus status) {
        return sos.list(user, status);
    }

    @GetMapping("/summary")
    public SosSummaryResponse summary(@AuthenticationPrincipal User user) {
        return sos.summary(user);
    }

    @GetMapping("/{id}")
    public SosResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return sos.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SosResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody CreateSosRequest req) {
        return sos.create(user, req);
    }

    /** Only while the request is OPEN (409 otherwise). */
    @PutMapping("/{id}")
    public SosResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @Valid @RequestBody UpdateSosRequest req) {
        return sos.update(user, id, req);
    }

    /** Body {"status": "...", "responderNote": "..."}. Disallowed transitions return 409. */
    @PatchMapping("/{id}/status")
    public SosResponse changeStatus(@AuthenticationPrincipal User user, @PathVariable Long id,
                                    @Valid @RequestBody SosStatusUpdateRequest req) {
        return sos.changeStatus(user, id, req);
    }

    /** Only RESOLVED or CANCELLED requests (409 otherwise). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        sos.delete(user, id);
    }

    // Controller-local handlers: they only apply to this controller and keep the global {message, fieldErrors} body.

    /** Service rules (coordinate pair, phone digits) with the field they belong to. */
    @ExceptionHandler(InvalidSosException.class)
    public ResponseEntity<ApiError> handleInvalid(InvalidSosException ex) {
        return ResponseEntity.badRequest().body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }

    /** e.g. ?status=FOO or a non-numeric id: a 400 instead of the generic 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleBadParam(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(new ApiError("Invalid value for '" + ex.getName() + "'", Map.of()));
    }
}
