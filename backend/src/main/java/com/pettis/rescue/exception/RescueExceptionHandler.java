// Field errors for blood, volunteer, rescue and foster pages.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.exception;

import com.pettis.blooddonors.controller.BloodController;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.rescue.controller.FosterController;
import com.pettis.rescue.controller.RescueController;
import com.pettis.rescue.controller.VolunteerController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the blood-donor, volunteer, rescue and foster controllers (Module 3, Pronoy): keeps field errors and bad
 * query parameters in the shared {"message", "fieldErrors"} format, like CareExceptionHandler. Everything else still
 * goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {BloodController.class, VolunteerController.class, RescueController.class,
        FosterController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RescueExceptionHandler {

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
