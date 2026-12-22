// Allergies, medicines, operations and other health entries.
// Feature: Health Records.
package com.pettis.healthrecords.controller;

import com.pettis.auth.model.User;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.healthrecords.dto.HealthRecordDtos.*;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.service.HealthRecordService;
import com.pettis.healthrecords.service.HealthRecordService.InvalidRecordException;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/health-records")
public class HealthRecordController {

    private final HealthRecordService healthRecords;

    public HealthRecordController(HealthRecordService healthRecords) {
        this.healthRecords = healthRecords;
    }

    /** Both filters are optional. Newest record first. */
    @GetMapping
    public List<HealthRecordResponse> list(@AuthenticationPrincipal User user,
                                           @RequestParam(required = false) Long petId,
                                           @RequestParam(required = false) RecordType type) {
        return healthRecords.list(user, petId, type);
    }

    /** Without petId the summary covers all of the user's pets. */
    @GetMapping("/summary")
    public HealthSummaryResponse summary(@AuthenticationPrincipal User user,
                                         @RequestParam(required = false) Long petId) {
        return healthRecords.summary(user, petId);
    }

    @GetMapping("/{id}")
    public HealthRecordResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return healthRecords.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HealthRecordResponse create(@AuthenticationPrincipal User user,
                                       @Valid @RequestBody HealthRecordRequest req) {
        return healthRecords.create(user, req);
    }

    @PutMapping("/{id}")
    public HealthRecordResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                                       @Valid @RequestBody HealthRecordRequest req) {
        return healthRecords.update(user, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        healthRecords.delete(user, id);
    }

    /** Body {"done": true|false}. Returns the updated record. */
    @PatchMapping("/{id}/follow-up-done")
    public HealthRecordResponse setFollowUpDone(@AuthenticationPrincipal User user, @PathVariable Long id,
                                                @Valid @RequestBody FollowUpDoneRequest req) {
        return healthRecords.setFollowUpDone(user, id, req.done());
    }

    /** Uploads a PDF, JPG or PNG (max 5 MB) and returns its URL. Put it in attachmentUrl when saving. */
    @PostMapping(value = "/attachment", consumes = "multipart/form-data")
    public PhotoResponse uploadAttachment(@RequestParam("file") MultipartFile file) {
        return new PhotoResponse(healthRecords.storeAttachment(file));
    }

    // Controller-local handlers: they only apply to this controller and keep the global {message, fieldErrors} body.

    /** Service rules (future date, follow-up order, allergy severity) with the field they belong to. */
    @ExceptionHandler(InvalidRecordException.class)
    public ResponseEntity<ApiError> handleInvalid(InvalidRecordException ex) {
        return ResponseEntity.badRequest().body(new ApiError(ex.getMessage(), ex.getFieldErrors()));
    }

    /** e.g. ?type=FOO or a non-numeric id: a 400 instead of the generic 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleBadParam(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(new ApiError("Invalid value for '" + ex.getName() + "'", Map.of()));
    }
}
