// Field errors for login, vets, consultations and adoption.
// Feature: Shared code.
package com.pettis.common.exception;

import com.pettis.adoption.controller.AdoptionController;
import com.pettis.auth.controller.AuthController;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.televet.controller.ConsultationController;
import com.pettis.televet.controller.VetController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the Module 3 controllers (and AuthController, for vet registration field errors): keeps field errors and
 * bad query parameters in the shared {"message", "fieldErrors"} format. Everything else still goes to
 * GlobalExceptionHandler. AuthController has no query or path parameters, so only CareFieldException applies to it.
 */
@RestControllerAdvice(assignableTypes = {AuthController.class, VetController.class, ConsultationController.class,
        AdoptionController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CareExceptionHandler {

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
