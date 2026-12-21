// Field errors for lost and found reports.
// Feature: Lost and Found.
package com.pettis.lostfound.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.lostfound.controller.PetReportController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Only for PetReportController: returns service-side field errors in the shared
 * {"message", "fieldErrors"} format. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = PetReportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LostFoundExceptionHandler {

    @ExceptionHandler(PetReportFieldException.class)
    public ResponseEntity<ApiError> handleField(PetReportFieldException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }
}
