// Field errors for communities and messages.
// Feature: Communities.
package com.pettis.communities.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.communities.controller.CommunityController;
import com.pettis.communities.controller.DiscussionController;
import com.pettis.messaging.controller.MessagingController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Only for the Communities and Messaging controllers: keeps field errors (and bad query parameters such as
 * topic=FOO) in the shared {"message", "fieldErrors"} format. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {CommunityController.class, DiscussionController.class,
        MessagingController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CommunityExceptionHandler {

    @ExceptionHandler(CommunityFieldException.class)
    public ResponseEntity<ApiError> handleField(CommunityFieldException ex) {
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
