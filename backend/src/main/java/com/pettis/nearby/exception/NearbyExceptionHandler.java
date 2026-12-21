// Field errors for the place search.
// Feature: Nearby Services.
package com.pettis.nearby.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.nearby.controller.NearbyPlaceController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for NearbyPlaceController: returns query-parameter problems in the shared {"message", "fieldErrors"}
 * format (for example lat=abc). Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = NearbyPlaceController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class NearbyExceptionHandler {

    @ExceptionHandler(NearbyFieldException.class)
    public ResponseEntity<ApiError> handleField(NearbyFieldException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleType(MethodArgumentTypeMismatchException ex) {
        String field = ex.getName();
        String message = field + " must be a number";
        if ("openNow".equals(field)) {
            message = "openNow must be true or false";
        }
        return ResponseEntity.badRequest().body(new ApiError(message, Map.of(field, message)));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissing(MissingServletRequestParameterException ex) {
        String field = ex.getParameterName();
        String message = field + " is required";
        return ResponseEntity.badRequest().body(new ApiError(message, Map.of(field, message)));
    }
}
