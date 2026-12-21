// Field errors for the shop and refills.
// Feature: Marketplace.
package com.pettis.marketplace.exception;

import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.marketplace.controller.ShopController;
import com.pettis.refill.controller.RefillController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the marketplace and Smart Refill controllers (Module 3, Anik): keeps field errors (CareFieldException)
 * and bad query parameters in the shared {"message", "fieldErrors"} format, like CareExceptionHandler and
 * ServicesExceptionHandler do for their controllers. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {ShopController.class, RefillController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ShopExceptionHandler {

    @ExceptionHandler(CareFieldException.class)
    public ResponseEntity<ApiError> handleField(CareFieldException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleType(MethodArgumentTypeMismatchException ex) {
        String message = "Invalid value for '" + ex.getName() + "'";
        return ResponseEntity.badRequest().body(new ApiError(message, Map.of(ex.getName(), message)));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissing(MissingServletRequestParameterException ex) {
        String message = ex.getParameterName() + " is required";
        return ResponseEntity.badRequest().body(new ApiError(message, Map.of(ex.getParameterName(), message)));
    }
}
