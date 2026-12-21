// Daily job that starts the vaccination reminders.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.service;

import com.pettis.vaccinations.dto.VaccinationDtos.RunRemindersResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Once a day (08:00 app time by default) emails every owner whose vaccination reminder is due. */
@Component
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    private final VaccinationReminderService reminders;

    public ReminderScheduler(VaccinationReminderService reminders) {
        this.reminders = reminders;
    }

    // ===== IMPORTANT: scheduled job, every day at 08:00 unless reminder.cron says otherwise =====
    @Scheduled(cron = "${reminder.cron:0 0 8 * * *}", zone = "${app.timezone:Asia/Dhaka}")
    public void sendDueReminders() {
        try {
            RunRemindersResponse result = reminders.runForAll();
            log.info("Vaccination reminder check finished: {}", result.message());
        } catch (Exception e) {
            log.warn("Vaccination reminder check failed: {}", e.getClass().getSimpleName());
        }
    }
}
