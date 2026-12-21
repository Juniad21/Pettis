// Vaccination records; only the owner can see or change them.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.petid.model.Pet;
import com.pettis.petid.service.PetService;
import com.pettis.vaccinations.dto.VaccinationDtos.*;
import com.pettis.vaccinations.model.DueStatus;
import com.pettis.vaccinations.model.Vaccination;
import com.pettis.vaccinations.repository.VaccinationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Vaccination records (Stage 2). Pets are always loaded through PetService so ownership is enforced. */
@Service
public class VaccinationService {

    /** DUE_SOON covers today up to this many days ahead. */
    public static final int DUE_SOON_DAYS = 30;
    public static final int DEFAULT_REMINDER_DAYS = 7;

    private final VaccinationRepository vaccinations;
    private final PetService petService;
    private final AppProperties props;

    public VaccinationService(VaccinationRepository vaccinations, PetService petService, AppProperties props) {
        this.vaccinations = vaccinations;
        this.petService = petService;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<VaccinationResponse> list(User owner, Long petId) {
        List<Vaccination> found;
        if (petId == null) {
            found = vaccinations.findForOwner(owner);
        } else {
            Pet pet = petService.find(owner, petId); // 404 for someone else's pet
            found = vaccinations.findForOwnerAndPet(owner, pet.getId());
        }
        LocalDate today = today();
        return found.stream().map(v -> toResponse(v, today)).toList();
    }

    @Transactional(readOnly = true)
    public List<VaccinationResponse> upcoming(User owner, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        LocalDate today = today();
        return vaccinations.findUpcomingForOwner(owner, today, PageRequest.of(0, size)).stream()
                .map(v -> toResponse(v, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public VaccinationResponse get(User owner, Long id) {
        return toResponse(find(owner, id));
    }

    @Transactional
    public VaccinationResponse create(User owner, VaccinationRequest req) {
        Pet pet = petService.find(owner, req.petId());
        Vaccination v = new Vaccination();
        apply(v, pet, req);
        return toResponse(vaccinations.save(v));
    }

    @Transactional
    public VaccinationResponse update(User owner, Long id, VaccinationRequest req) {
        Vaccination v = find(owner, id);
        Pet pet = petService.find(owner, req.petId());
        apply(v, pet, req);
        return toResponse(vaccinations.save(v));
    }

    @Transactional
    public void delete(User owner, Long id) {
        vaccinations.delete(find(owner, id));
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    /** Loads a record of one of the owner's pets, or 404. */
    public Vaccination find(User owner, Long id) {
        return vaccinations.findByIdAndOwner(id, owner)
                .orElseThrow(() -> ApiException.notFound("Vaccination record not found"));
    }

    public LocalDate today() {
        return LocalDate.now(ZoneId.of(props.timezone()));
    }

    public VaccinationResponse toResponse(Vaccination v) {
        return toResponse(v, today());
    }

    private VaccinationResponse toResponse(Vaccination v, LocalDate today) {
        Pet pet = v.getPet();
        LocalDate due = v.getNextDueOn();
        boolean reminderSent = due != null && due.equals(v.getLastReminderFor());
        return new VaccinationResponse(v.getId(), pet.getId(), pet.getName(), UploadUrls.current(pet.getPhotoUrl()),
                v.getVaccineName(), v.getVaccinatedOn(), due, daysUntil(today, due), dueStatus(today, due),
                UploadUrls.current(v.getCertificateUrl()), v.getNotes(), v.isReminderEnabled(), v.getReminderDaysBefore(),
                reminderSent);
    }

    private void apply(Vaccination v, Pet pet, VaccinationRequest req) {
        LocalDate today = today();
        if (req.vaccinatedOn().isAfter(today)) {
            throw ApiException.badRequest("Vaccination date cannot be in the future");
        }
        if (req.nextDueOn() != null && !req.nextDueOn().isAfter(req.vaccinatedOn())) {
            throw ApiException.badRequest("Next due date must be after the vaccination date");
        }
        boolean reminder = Boolean.TRUE.equals(req.reminderEnabled());
        if (reminder && req.nextDueOn() == null) {
            throw ApiException.badRequest("Set a next due date to turn on email reminders");
        }

        v.setPet(pet);
        v.setVaccineName(req.vaccineName().trim());
        v.setVaccinatedOn(req.vaccinatedOn());
        v.setNextDueOn(req.nextDueOn());
        v.setCertificateUrl(blankToNull(req.certificateUrl()));
        v.setNotes(blankToNull(req.notes()));
        v.setReminderEnabled(reminder);
        v.setReminderDaysBefore(req.reminderDaysBefore() == null ? DEFAULT_REMINDER_DAYS : req.reminderDaysBefore());
    }

    // ---------- Pure helpers (unit tested) ----------

    public static DueStatus dueStatus(LocalDate today, LocalDate nextDueOn) {
        if (nextDueOn == null) {
            return DueStatus.NONE;
        }
        if (nextDueOn.isBefore(today)) {
            return DueStatus.OVERDUE;
        }
        return daysUntil(today, nextDueOn) <= DUE_SOON_DAYS ? DueStatus.DUE_SOON : DueStatus.UPCOMING;
    }

    /** Whole days from today to the due date; negative when overdue, null when there is no due date. */
    public static Long daysUntil(LocalDate today, LocalDate nextDueOn) {
        return nextDueOn == null ? null : ChronoUnit.DAYS.between(today, nextDueOn);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
