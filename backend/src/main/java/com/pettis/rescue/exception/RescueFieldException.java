// An error that belongs to one or more form fields.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.exception;

import com.pettis.common.exception.CareFieldException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * A field error from the blood-donor, volunteer, rescue and foster features (Module 3, Pronoy). It extends
 * CareFieldException, so every handler that already understands CareFieldException keeps the field errors too.
 */
public class RescueFieldException extends CareFieldException {

    public RescueFieldException(HttpStatus status, Map<String, String> fieldErrors) {
        super(status, fieldErrors);
    }

    public RescueFieldException(Map<String, String> fieldErrors) {
        super(fieldErrors);
    }

    public RescueFieldException(String field, String message) {
        super(field, message);
    }
}
