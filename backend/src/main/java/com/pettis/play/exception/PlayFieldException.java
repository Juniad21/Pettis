// An error that belongs to one or more form fields.
// Feature: Games and Challenges.
package com.pettis.play.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A Module 3 (Moune: AI Pet Studio, Play & Challenges) error that belongs to one or more fields. It extends
 * ApiException, so even without PlayExceptionHandler it is still a clean error with the right status.
 */
public class PlayFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public PlayFieldException(HttpStatus status, Map<String, String> fieldErrors) {
        super(status, fieldErrors.values().stream().findFirst().orElse("Invalid request"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public PlayFieldException(Map<String, String> fieldErrors) {
        this(HttpStatus.BAD_REQUEST, fieldErrors);
    }

    public PlayFieldException(String field, String message) {
        this(Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
