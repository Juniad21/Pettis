// An error that belongs to one or more form fields.
// Feature: Communities.
package com.pettis.communities.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A Communities or Messaging error that belongs to one or more fields (name taken, query too short...). It extends
 * ApiException, so even without CommunityExceptionHandler it is still a clean error with the right status.
 */
public class CommunityFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public CommunityFieldException(HttpStatus status, Map<String, String> fieldErrors) {
        super(status, fieldErrors.values().stream().findFirst().orElse("Invalid request"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public CommunityFieldException(String field, String message) {
        this(HttpStatus.BAD_REQUEST, Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
