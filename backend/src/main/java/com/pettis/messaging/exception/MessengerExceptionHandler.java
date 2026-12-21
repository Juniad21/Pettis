// Field errors for chat and messages.
// Feature: Messages and group chat.
package com.pettis.messaging.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.messaging.controller.CommunityChatController;
import com.pettis.messaging.controller.MessengerController;
import com.pettis.notifications.controller.NotificationController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Keeps field errors in the shared {"message", "fieldErrors"} format for the messenger controllers (the same as
 * CommunityExceptionHandler does for Communities and Messaging). Everything else goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = {CommunityChatController.class, MessengerController.class,
        NotificationController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MessengerExceptionHandler {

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
