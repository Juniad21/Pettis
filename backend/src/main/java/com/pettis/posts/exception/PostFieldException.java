// An error that belongs to one or more form fields.
// Feature: Pet Posts.
package com.pettis.posts.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A Pet Posts error that belongs to one or more fields (caption too short, file too large...). It extends
 * ApiException, so even without PostExceptionHandler it is still a clean error with the right status.
 */
public class PostFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public PostFieldException(HttpStatus status, Map<String, String> fieldErrors) {
        super(status, fieldErrors.values().stream().findFirst().orElse("Invalid request"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public PostFieldException(String field, String message) {
        this(HttpStatus.BAD_REQUEST, Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
