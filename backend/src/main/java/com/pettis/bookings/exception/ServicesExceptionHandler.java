// Field errors for services, bookings and transport.
// Feature: Services and Bookings.
package com.pettis.bookings.exception;

import com.pettis.bookings.controller.BookingController;
import com.pettis.bookings.controller.ProviderController;
import com.pettis.bookings.controller.ServiceDirectoryController;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.transport.controller.TransportController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the service discovery, booking, provider and transport controllers (Module 3, Zarif): keeps field errors
 * and bad query parameters in the shared {"message", "fieldErrors"} format, like CareExceptionHandler does for the
 * Tele-Vet and Adoption controllers. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {ServiceDirectoryController.class, BookingController.class,
        ProviderController.class, TransportController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServicesExceptionHandler {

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
