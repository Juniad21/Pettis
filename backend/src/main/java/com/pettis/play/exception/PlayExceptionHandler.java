// Field errors for AI images and games.
// Feature: Games and Challenges.
package com.pettis.play.exception;

import com.pettis.aistudio.controller.AiStudioController;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.play.controller.PlayController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the AI Pet Studio and Play & Challenges controllers: keeps field errors and bad query parameters in the
 * shared {"message", "fieldErrors"} format. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {AiStudioController.class, PlayController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PlayExceptionHandler {

    @ExceptionHandler(PlayFieldException.class)
    public ResponseEntity<ApiError> handleField(PlayFieldException ex) {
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
