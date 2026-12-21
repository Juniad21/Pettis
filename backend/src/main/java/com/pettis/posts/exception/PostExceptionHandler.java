// Field errors for posts.
// Feature: Pet Posts.
package com.pettis.posts.exception;

import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.posts.controller.PostController;
import com.pettis.posts.service.PostMediaService;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Only for PostController: keeps field errors (and bad query parameters) in the shared {"message", "fieldErrors"}
 * format, which GlobalExceptionHandler drops for ApiException. Everything else still goes to GlobalExceptionHandler.
 */
@RestControllerAdvice(assignableTypes = PostController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PostExceptionHandler {

    @ExceptionHandler(PostFieldException.class)
    public ResponseEntity<ApiError> handleField(PostFieldException ex) {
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

    /** Two identical requests at once (double click): the unique key on likes, saves or reports refused one. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDuplicate(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("That was already done. Please refresh the page.", Map.of()));
    }

    /** A multipart upload over the server's 8 MB part limit (large videos are sent as a raw body instead). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ApiError(PostMediaService.TOO_LARGE_IMAGE, Map.of("file", PostMediaService.TOO_LARGE_IMAGE)));
    }
}
