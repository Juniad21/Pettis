// Daily job that reminds owners to refill.
// Feature: Smart Refill.
package com.pettis.refill.service;

import com.pettis.refill.model.RefillStatus;
import com.pettis.refill.repository.RefillPlanRepository;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily Smart Refill reminders (Module 3, Anik), 08:00 Dhaka time. One REFILL_DUE notification per plan and cycle:
 * a plan is reminded when nextDueDate minus remindDaysBefore has arrived and no reminder was sent for that due date.
 * Each plan runs in its own transaction and try/catch, so one failure never stops the others. Scheduling is already
 * enabled by SchedulingConfig.
 */
@Component
public class RefillReminderJob {

    private static final Logger log = LoggerFactory.getLogger(RefillReminderJob.class);

    private final RefillPlanRepository plans;
    private final RefillPlanService refills;

    public RefillReminderJob(RefillPlanRepository plans, RefillPlanService refills) {
        this.plans = plans;
        this.refills = refills;
    }

    // ===== IMPORTANT: scheduled job, every day at 08:00 Dhaka time =====
    @Scheduled(cron = "0 0 8 * * *", zone = "Asia/Dhaka")
    public void sendDueReminders() {
        LocalDate today = RefillMath.today();
        List<Long> ids;
        try {
            ids = plans.findReminderCandidates(RefillStatus.ACTIVE, today.plusDays(RefillPlanService.MAX_REMIND));
        } catch (Exception e) {
            log.warn("Refill reminder lookup failed: {}", e.getMessage());
            return;
        }
        int sent = 0;
        for (Long id : ids) {
            try {
                if (refills.remindIfDue(id, today)) {
                    sent++;
                }
            } catch (Exception e) {
                log.warn("Refill reminder for plan {} failed: {}", id, e.getMessage());
            }
        }
        if (sent > 0) {
            log.info("Sent {} refill reminder(s)", sent);
        }
    }
}
