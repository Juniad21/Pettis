// Vaccination records and reminder emails.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.controller;

import com.pettis.auth.model.User;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.notifications.external.EmailService;
import com.pettis.notifications.external.MailService;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import com.pettis.vaccinations.dto.VaccinationDtos.*;
import com.pettis.vaccinations.service.VaccinationReminderService;
import com.pettis.vaccinations.service.VaccinationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/vaccinations")
public class VaccinationController {

    /** PhotoStorageService crops to a square for pet photos; certificates must stay uncropped. */
    private static final String SQUARE_CROP = "/upload/c_fill,g_auto,w_600,h_600,q_auto,f_auto/";
    private static final String NO_CROP = "/upload/q_auto,f_auto/";

    private final VaccinationService vaccinations;
    private final VaccinationReminderService reminders;
    private final EmailService email;
    private final PhotoStorageService photos;
    private MailService mail;

    public VaccinationController(VaccinationService vaccinations, VaccinationReminderService reminders,
                                 EmailService email, PhotoStorageService photos) {
        this.vaccinations = vaccinations;
        this.reminders = reminders;
        this.email = email;
        this.photos = photos;
    }

    /** SMTP mail, the fallback when no mail API key is set. */
    @Autowired(required = false)
    void setMail(MailService mail) {
        this.mail = mail;
    }

    @GetMapping
    public List<VaccinationResponse> list(@AuthenticationPrincipal User user,
                                          @RequestParam(required = false) Long petId) {
        return vaccinations.list(user, petId);
    }

    @GetMapping("/upcoming")
    public List<VaccinationResponse> upcoming(@AuthenticationPrincipal User user,
                                              @RequestParam(defaultValue = "5") int limit) {
        return vaccinations.upcoming(user, limit);
    }

    @GetMapping("/email-status")
    public EmailStatusResponse emailStatus() {
        if (!email.isConfigured() && mail != null && mail.smtpReady()) {
            return new EmailStatusResponse("smtp", true, null);
        }
        return new EmailStatusResponse(email.provider(), email.isConfigured(),
                email.senderEmail().isEmpty() ? null : email.senderEmail());
    }

    @GetMapping("/{id}")
    public VaccinationResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return vaccinations.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VaccinationResponse create(@AuthenticationPrincipal User user,
                                      @Valid @RequestBody VaccinationRequest req) {
        return vaccinations.create(user, req);
    }

    @PutMapping("/{id}")
    public VaccinationResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                                      @Valid @RequestBody VaccinationRequest req) {
        return vaccinations.update(user, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        vaccinations.delete(user, id);
    }

    /** Uploads a certificate image (JPG, PNG, WEBP, GIF) and returns its URL, uncropped. */
    @PostMapping(value = "/certificate", consumes = "multipart/form-data")
    public PhotoResponse uploadCertificate(@RequestParam("file") MultipartFile file) {
        return new PhotoResponse(photos.store(file).replace(SQUARE_CROP, NO_CROP));
    }

    /** Demo button: emails this record's reminder to the logged-in user right now. Always 200. */
    @PostMapping("/{id}/send-reminder")
    public ReminderResult sendReminder(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return reminders.sendTest(user, id);
    }

    /** Runs the daily due check now, for the current user's records only. */
    @PostMapping("/reminders/run")
    public RunRemindersResponse runReminders(@AuthenticationPrincipal User user) {
        return reminders.runFor(user);
    }
}
