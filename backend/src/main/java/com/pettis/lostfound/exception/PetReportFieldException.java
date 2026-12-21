// A report error that belongs to one form field.
// Feature: Lost and Found.
package com.pettis.lostfound.exception;

import com.pettis.common.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A 400 from the Lost &amp; Found service that belongs to one form field (date in the future, half a coordinate
 * pair...). It extends ApiException, so even without LostFoundExceptionHandler it is still a clean 400.
 */
public class PetReportFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public PetReportFieldException(String field, String message) {
        super(HttpStatus.BAD_REQUEST, message);
        this.fieldErrors = Map.of(field, message);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
