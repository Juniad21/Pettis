// A photo that cannot be accepted (type, size or unreadable).
// Feature: Shared code.
package com.pettis.common.exception;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** A photo that cannot be accepted (wrong type, too large, unreadable). Shown next to the photo field of the form. */
public class UploadFieldException extends ApiException {

    private final Map<String, String> fieldErrors;

    public UploadFieldException(HttpStatus status, String message) {
        super(status, message);
        this.fieldErrors = Map.of("file", message);
    }

    public UploadFieldException(String message) {
        this(HttpStatus.BAD_REQUEST, message);
    }

    @Override
    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
