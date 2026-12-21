// A search error that belongs to one field.
// Feature: Nearby Services.
package com.pettis.nearby.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A 400 from the Nearby Services Map that belongs to one or more query parameters (lat, lng, radiusKm...).
 * It extends ApiException, so even without NearbyExceptionHandler it is still a clean 400.
 */
public class NearbyFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public NearbyFieldException(Map<String, String> fieldErrors) {
        super(HttpStatus.BAD_REQUEST, fieldErrors.values().stream().findFirst().orElse("Invalid request"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public NearbyFieldException(String field, String message) {
        this(Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
