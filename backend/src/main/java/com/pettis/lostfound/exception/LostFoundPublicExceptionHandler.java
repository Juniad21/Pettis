// Field errors for the public sighting form.
// Feature: Lost and Found.
package com.pettis.lostfound.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.lostfound.controller.LostFoundPublicController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Only for LostFoundPublicController: returns the sighting form's field errors in the shared
 * {"message", "fieldErrors"} format. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = LostFoundPublicController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LostFoundPublicExceptionHandler {

    @ExceptionHandler(PetSightingValidationException.class)
    public ResponseEntity<ApiError> handleFields(PetSightingValidationException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }
}
