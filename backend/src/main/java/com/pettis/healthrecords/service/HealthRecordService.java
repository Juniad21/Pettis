// Health records; only the owner can see or change them.
// Feature: Health Records.
package com.pettis.healthrecords.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.storage.UploadFolder;
import com.pettis.common.storage.UploadUrls;
import com.pettis.healthrecords.dto.HealthRecordDtos.*;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.model.Severity;
import com.pettis.healthrecords.repository.HealthRecordRepository;
import com.pettis.petid.model.Pet;
import com.pettis.petid.service.PetService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Digital pet health records (Stage 3). Pets are always loaded through PetService so ownership is enforced. */
@Service
public class HealthRecordService {

    public static final long MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024;
    public static final String PDF_TYPE = "application/pdf";
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png");
    /** PhotoStorageService crops to a square for pet photos; attachments must stay uncropped (as in Stage 2). */
    private static final String SQUARE_CROP = "/upload/c_fill,g_auto,w_600,h_600,q_auto,f_auto/";
    private static final String NO_CROP = "/upload/q_auto,f_auto/";

    private final HealthRecordRepository records;
    private final PetService petService;
    private final PhotoStorageService photos;
    private final AppProperties props;

    public HealthRecordService(HealthRecordRepository records, PetService petService, PhotoStorageService photos,
                               AppProperties props) {
        this.records = records;
        this.petService = petService;
        this.photos = photos;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<HealthRecordResponse> list(User owner, Long petId, RecordType type) {
        List<HealthRecord> found;
        if (petId == null) {
            found = type == null ? records.findForOwner(owner) : records.findForOwnerAndType(owner, type);
        } else {
            Pet pet = petService.find(owner, petId); // 404 for someone else's pet
            found = type == null
                    ? records.findForOwnerAndPet(owner, pet.getId())
                    : records.findForOwnerAndPetAndType(owner, pet.getId(), type);
        }
        LocalDate today = today();
        return found.stream().map(r -> toResponse(r, today)).toList();
    }

    @Transactional(readOnly = true)
    public HealthRecordResponse get(User owner, Long id) {
        return toResponse(find(owner, id), today());
    }

    @Transactional
    public HealthRecordResponse create(User owner, HealthRecordRequest req) {
        Pet pet = petService.find(owner, req.petId()); // 404 for someone else's pet
        HealthRecord r = new HealthRecord();
        apply(r, pet, req);
        return toResponse(records.saveAndFlush(r), today());
    }

    @Transactional
    public HealthRecordResponse update(User owner, Long id, HealthRecordRequest req) {
        HealthRecord r = find(owner, id);
        Pet pet = petService.find(owner, req.petId());
        apply(r, pet, req);
        // Flush so @PreUpdate has set updatedAt before the response is built
        return toResponse(records.saveAndFlush(r), today());
    }

    @Transactional
    public void delete(User owner, Long id) {
        records.delete(find(owner, id));
    }

    /** Marks the follow-up as done (or not done again). 404 if not yours, 400 if there is no follow-up date. */
    @Transactional
    public HealthRecordResponse setFollowUpDone(User owner, Long id, boolean done) {
        HealthRecord r = find(owner, id);
        if (r.getFollowUpDate() == null) {
            throw ApiException.badRequest("This record has no follow-up date to mark as done");
        }
        r.setFollowUpDone(done);
        return toResponse(records.saveAndFlush(r), today());
    }

    @Transactional(readOnly = true)
    public HealthSummaryResponse summary(User owner, Long petId) {
        List<HealthRecord> found;
        if (petId == null) {
            found = records.findForOwner(owner);
        } else {
            Pet pet = petService.find(owner, petId);
            found = records.findForOwnerAndPet(owner, pet.getId());
        }
        return summarize(petId, found, today());
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    /** Loads a record of one of the owner's pets, or 404 (also when it exists but belongs to someone else). */
    public HealthRecord find(User owner, Long id) {
        return records.findByIdAndOwner(id, owner)
                .orElseThrow(() -> ApiException.notFound("Health record not found"));
    }

    public LocalDate today() {
        return LocalDate.now(ZoneId.of(props.timezone()));
    }

    /**
     * Stores a PDF, JPG or PNG (max 5 MB) and returns its URL. Images go through the Stage 1 PhotoStorageService
     * (Cloudinary, or local ./uploads), uncropped. PhotoStorageService only accepts images, so PDFs are written
     * to the same local upload folder, which WebConfig already serves at /uploads/**.
     */
    public String storeAttachment(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a file to upload");
        }
        if (file.getSize() > MAX_ATTACHMENT_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File is too large (max 5 MB)");
        }
        String contentType = file.getContentType();
        String type = contentType == null ? "" : contentType.toLowerCase();
        if (IMAGE_TYPES.contains(type)) {
            return photos.store(file).replace(SQUARE_CROP, NO_CROP);
        }
        if (!PDF_TYPE.equals(type)) {
            throw ApiException.badRequest("Only PDF, JPG or PNG files are allowed");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read the uploaded file");
        }
        if (!isPdf(bytes)) {
            throw ApiException.badRequest("This file is not a valid PDF");
        }
        try {
            return PublicLinks.upload(props, UploadFolder.save(props, bytes, "pdf"));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the file");
        }
    }

    private HealthRecordResponse toResponse(HealthRecord r, LocalDate today) {
        Pet pet = r.getPet();
        LocalDate followUp = r.getFollowUpDate();
        return new HealthRecordResponse(r.getId(), pet.getId(), pet.getName(), UploadUrls.current(pet.getPhotoUrl()), r.getType(),
                r.getTitle(), r.getRecordDate(), r.getDetails(), r.getSeverity(), r.getVetName(),
                r.getClinicName(), r.getDiagnosis(), r.getTreatment(), r.getMedication(), followUp,
                followUp == null ? null : ChronoUnit.DAYS.between(today, followUp), r.isFollowUpDoneFlag(),
                UploadUrls.current(r.getAttachmentUrl()), r.getCreatedAt(), r.getUpdatedAt());
    }

    private void apply(HealthRecord r, Pet pet, HealthRecordRequest req) {
        Map<String, String> problems = validate(req, today());
        if (!problems.isEmpty()) {
            throw new InvalidRecordException(problems);
        }
        r.setPet(pet);
        r.setType(req.type());
        r.setTitle(req.title().trim());
        r.setRecordDate(req.recordDate());
        r.setDetails(blankToNull(req.details()));
        r.setSeverity(req.severity());
        r.setVetName(blankToNull(req.vetName()));
        r.setClinicName(blankToNull(req.clinicName()));
        r.setDiagnosis(blankToNull(req.diagnosis()));
        r.setTreatment(blankToNull(req.treatment()));
        r.setMedication(blankToNull(req.medication()));
        // A new or removed follow-up date is a different follow-up, so it starts as not done
        if (!Objects.equals(r.getFollowUpDate(), req.followUpDate())) {
            r.setFollowUpDone(false);
        }
        r.setFollowUpDate(req.followUpDate());
        r.setAttachmentUrl(blankToNull(req.attachmentUrl()));
    }

    // ---------- Pure helpers (unit tested) ----------

    /**
     * Rules the DTO annotations cannot express. Returns field -> message (empty when valid).
     * Assumes the @NotNull fields are present (bean validation runs first).
     */
    public static Map<String, String> validate(HealthRecordRequest req, LocalDate today) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.recordDate() != null && req.recordDate().isAfter(today)) {
            problems.put("recordDate", "Record date cannot be in the future");
        }
        if (req.followUpDate() != null && req.recordDate() != null
                && req.followUpDate().isBefore(req.recordDate())) {
            problems.put("followUpDate", "Follow-up date cannot be before the record date");
        }
        if (req.type() == RecordType.ALLERGY && req.severity() == null) {
            problems.put("severity", "Please choose how severe the allergy is");
        }
        return problems;
    }

    /**
     * Allergies (most severe first), counts per type, latest vet visit and the next follow-up from today on
     * (follow-ups marked done are skipped).
     */
    public static HealthSummaryResponse summarize(Long petId, List<HealthRecord> list, LocalDate today) {
        Map<RecordType, Long> counts = new EnumMap<>(RecordType.class);
        Arrays.stream(RecordType.values()).forEach(t -> counts.put(t, 0L));
        LocalDate lastVetVisit = null;
        LocalDate nextFollowUp = null;

        for (HealthRecord r : list) {
            counts.merge(r.getType(), 1L, Long::sum);
            if (r.getType() == RecordType.VET_VISIT
                    && (lastVetVisit == null || r.getRecordDate().isAfter(lastVetVisit))) {
                lastVetVisit = r.getRecordDate();
            }
            LocalDate f = r.getFollowUpDate();
            if (f != null && !r.isFollowUpDoneFlag() && !f.isBefore(today)
                    && (nextFollowUp == null || f.isBefore(nextFollowUp))) {
                nextFollowUp = f;
            }
        }

        // SEVERE first; a missing severity (only possible via direct SQL) sorts last
        Comparator<Severity> worstFirst = Comparator.nullsLast(Comparator.<Severity>reverseOrder());
        List<AllergyItem> allergies = list.stream()
                .filter(r -> r.getType() == RecordType.ALLERGY)
                .sorted(Comparator.comparing(HealthRecord::getSeverity, worstFirst)
                        .thenComparing(HealthRecord::getTitle, String.CASE_INSENSITIVE_ORDER))
                .map(r -> new AllergyItem(r.getId(), r.getPet().getId(), r.getPet().getName(), r.getTitle(),
                        r.getSeverity()))
                .toList();

        return new HealthSummaryResponse(petId, allergies, Collections.unmodifiableMap(counts), list.size(),
                lastVetVisit, nextFollowUp);
    }

    static boolean isPdf(byte[] bytes) {
        byte[] magic = "%PDF-".getBytes(StandardCharsets.US_ASCII);
        return bytes.length >= magic.length && Arrays.equals(Arrays.copyOf(bytes, magic.length), magic);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** A 400 that also names the fields, so the form can show each message under its input. */
    public static class InvalidRecordException extends ApiException {
        private final Map<String, String> fieldErrors;

        public InvalidRecordException(Map<String, String> fieldErrors) {
            super(HttpStatus.BAD_REQUEST, fieldErrors.values().stream().findFirst().orElse("Validation failed"));
            this.fieldErrors = Map.copyOf(Objects.requireNonNull(fieldErrors));
        }

        public Map<String, String> getFieldErrors() {
            return fieldErrors;
        }
    }
}
