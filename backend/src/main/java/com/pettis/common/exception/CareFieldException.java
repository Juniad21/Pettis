// An error that belongs to one or more form fields.
// Feature: Shared code.
package com.pettis.common.exception;

import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A Module 3 (Tele-Vet, Adoption, vet registration) error that belongs to one or more fields. It extends
 * ApiException, so even without CareExceptionHandler it is still a clean error with the right status.
 */
public class CareFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public CareFieldException(HttpStatus status, Map<String, String> fieldErrors) {
        super(status, fieldErrors.values().stream().findFirst().orElse("Invalid request"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public CareFieldException(Map<String, String> fieldErrors) {
        this(HttpStatus.BAD_REQUEST, fieldErrors);
    }

    public CareFieldException(String field, String message) {
        this(Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
