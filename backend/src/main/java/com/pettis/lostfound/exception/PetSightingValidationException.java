// A sighting error with one message per field.
// Feature: Lost and Found.
package com.pettis.lostfound.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** A 400 from the public sighting form with one message per field (rendered by LostFoundPublicExceptionHandler). */
public class PetSightingValidationException extends ApiException {

    private final Map<String, String> fieldErrors;

    public PetSightingValidationException(Map<String, String> fieldErrors) {
        super(HttpStatus.BAD_REQUEST, fieldErrors.values().stream().findFirst().orElse("Please check the form"));
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
