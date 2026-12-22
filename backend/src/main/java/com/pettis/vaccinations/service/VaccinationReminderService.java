// Finds vaccines that are due and emails the owner.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.notifications.external.EmailService;
import com.pettis.notifications.external.MailService;
import com.pettis.petid.model.Pet;
import com.pettis.vaccinations.dto.VaccinationDtos.ReminderResult;
import com.pettis.vaccinations.dto.VaccinationDtos.RunRemindersResponse;
import com.pettis.vaccinations.model.Vaccination;
import com.pettis.vaccinations.repository.VaccinationRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/** Builds and sends vaccination reminder emails, and runs the daily "who is due" check. */
@Service
public class VaccinationReminderService {

    private static final Logger log = LoggerFactory.getLogger(VaccinationReminderService.class);
    /** Candidates are loaded this many days ahead, then filtered by each record's own reminderDaysBefore. */
    private static final int WINDOW_DAYS = 30;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final VaccinationRepository vaccinations;
    private final VaccinationService vaccinationService;
    private final EmailService email;
    private final AppProperties props;

    public VaccinationReminderService(VaccinationRepository vaccinations, VaccinationService vaccinationService,
                                      EmailService email, AppProperties props) {
        this.vaccinations = vaccinations;
        this.vaccinationService = vaccinationService;
        this.email = email;
        this.props = props;
    }

    private MailService mail;

    /** The shared mail door (SMTP first). Without it (unit tests) the EMAIL_* provider is used directly. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMail(MailService mail) {
        this.mail = mail;
    }

    /**
     * Emails the pet owner about this record. On success remembers the due date it was sent for,
     * so the daily check never sends the same reminder twice. The record must have its pet and the
     * pet's owner loaded (the repository queries join fetch them).
     */
    public ReminderResult sendReminder(Vaccination v) {
        ReminderResult result = deliver(v, v.getPet().getOwner());
        if (result.sent()) {
            v.setLastReminderFor(v.getNextDueOn());
            vaccinations.save(v);
        }
        return result;
    }

    /**
     * "Send test reminder now" button: sends straight away to the logged-in user. It does NOT mark the
     * reminder as sent, so the real scheduled reminder still goes out on time.
     */
    public ReminderResult sendTest(User user, Long vaccinationId) {
        Vaccination v = vaccinationService.find(user, vaccinationId); // 404 for other people's records
        return deliver(v, user);
    }

    /** Manual run for one user ("run now"). */
    public RunRemindersResponse runFor(User user) {
        LocalDate today = vaccinationService.today();
        return run(vaccinations.findDueForRemindersByOwner(user, today, today.plusDays(WINDOW_DAYS)), today);
    }

    /** Daily scheduled run over every user. */
    public RunRemindersResponse runForAll() {
        LocalDate today = vaccinationService.today();
        return run(vaccinations.findDueForReminders(today, today.plusDays(WINDOW_DAYS)), today);
    }

    private RunRemindersResponse run(List<Vaccination> candidates, LocalDate today) {
        List<Vaccination> due = candidates.stream()
                .filter(v -> VaccinationService.daysUntil(today, v.getNextDueOn()) <= v.getReminderDaysBefore())
                .filter(v -> v.getPet().getOwner().wantsEmails())
                .toList();
        int sent = 0;
        String lastError = null;
        for (Vaccination v : due) {
            try {
                ReminderResult result = sendReminder(v);
                if (result.sent()) {
                    sent++;
                } else {
                    lastError = result.message();
                }
            } catch (Exception e) {
                log.warn("Reminder for vaccination {} failed: {}", v.getId(), e.getClass().getSimpleName());
                lastError = "Could not save the reminder status. See the backend log.";
            }
        }
        return new RunRemindersResponse(due.size(), sent, runMessage(due.size(), sent, lastError));
    }

    static String runMessage(int checked, int sent, String lastError) {
        if (checked == 0) return "No reminders are due right now.";
        String summary = sent + " of " + checked + " due reminder(s) emailed.";
        return lastError == null ? summary : summary + " Last error: " + lastError;
    }

    private ReminderResult deliver(Vaccination v, User recipient) {
        boolean smtp = mail != null && mail.smtpReady();
        String problem = smtp ? null : email.configurationProblem();
        if (problem != null) {
            return new ReminderResult(false, problem);
        }
        if (v.getNextDueOn() == null) {
            return new ReminderResult(false, "Add a next due date to this record to send a reminder.");
        }
        Pet pet = v.getPet();
        long days = VaccinationService.daysUntil(vaccinationService.today(), v.getNextDueOn());
        String when = dueText(days);
        String subject = "Vaccination reminder: " + v.getVaccineName() + " for " + pet.getName() + " " + when;

        String html = html(recipient, pet, v, when);
        EmailService.SendResult sent = smtp
                ? mail.sendNow(recipient.getEmail(), recipient.getFullName(), subject, html, null)
                : email.send(recipient.getEmail(), recipient.getFullName(), subject, html);
        return sent.success()
                ? new ReminderResult(true, "Reminder sent to " + recipient.getEmail() + ".")
                : new ReminderResult(false, sent.message());
    }

    static String dueText(long days) {
        if (days == 0) return "is due today";
        if (days == 1) return "is due tomorrow";
        if (days > 1) return "is due in " + days + " days";
        if (days == -1) return "was due yesterday";
        return "was due " + (-days) + " days ago";
    }

    private String html(User recipient, Pet pet, Vaccination v, String when) {
        String petName = HtmlUtils.htmlEscape(pet.getName());
        String vaccine = HtmlUtils.htmlEscape(v.getVaccineName());
        String firstName = HtmlUtils.htmlEscape(firstName(recipient.getFullName()));
        String link = HtmlUtils.htmlEscape(PublicLinks.page(props, "/vaccinations"));
        return """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:520px;margin:0 auto;color:#1e293b">
                  <div style="background:#1f6b45;color:#ffffff;padding:16px 20px;border-radius:12px 12px 0 0">
                    <strong style="font-size:18px">Pettis</strong>
                    <span style="opacity:.8"> &middot; Vaccination reminder</span>
                  </div>
                  <div style="border:1px solid #dcf1e4;border-top:0;padding:20px;border-radius:0 0 12px 12px">
                    <p>Hi %s,</p>
                    <p><strong>%s</strong>'s <strong>%s</strong> vaccination %s.</p>
                    <table style="border-collapse:collapse;margin:12px 0;font-size:14px">
                      <tr><td style="padding:4px 12px 4px 0;color:#64748b">Pet</td><td><strong>%s</strong></td></tr>
                      <tr><td style="padding:4px 12px 4px 0;color:#64748b">Vaccine</td><td><strong>%s</strong></td></tr>
                      <tr><td style="padding:4px 12px 4px 0;color:#64748b">Due date</td><td><strong>%s</strong></td></tr>
                    </table>
                    <p><a href="%s" style="display:inline-block;background:#1f6b45;color:#ffffff;padding:10px 16px;border-radius:8px;text-decoration:none;font-weight:bold">View vaccination records</a></p>
                    <p style="font-size:12px;color:#94a3b8">A little care, right on time. You get this email because reminders are on for this record in Pettis.</p>
                  </div>
                </div>
                """.formatted(firstName, petName, vaccine, when, petName, vaccine,
                DATE.format(v.getNextDueOn()), link);
    }

    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "there";
        return fullName.trim().split("\\s+")[0];
    }
}
