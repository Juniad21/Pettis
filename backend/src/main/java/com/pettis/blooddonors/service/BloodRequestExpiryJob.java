// Scheduled job that closes blood requests that are too late.
// Feature: Blood Donors.
package com.pettis.blooddonors.service;

import com.pettis.blooddonors.model.BloodRequestStatus;
import com.pettis.blooddonors.repository.BloodRequestRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every 30 minutes, marks OPEN blood requests whose neededBy time has passed as EXPIRED, so they leave the board and
 * stop counting toward the requester's open requests. Scheduling is already enabled by SchedulingConfig. Errors are
 * logged; the next run tries again.
 */
@Component
public class BloodRequestExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(BloodRequestExpiryJob.class);

    private final BloodRequestRepository requests;

    public BloodRequestExpiryJob(BloodRequestRepository requests) {
        this.requests = requests;
    }

    // ===== IMPORTANT: scheduled job, every 30 minutes =====
    @Scheduled(fixedDelay = 30 * 60 * 1000L, initialDelay = 90 * 1000L)
    @Transactional
    public void expireOverdue() {
        try {
            int n = requests.expireOverdue(BloodRequestStatus.OPEN, BloodRequestStatus.EXPIRED, Instant.now());
            if (n > 0) {
                log.info("Marked {} overdue blood request(s) as expired", n);
            }
        } catch (RuntimeException e) {
            log.warn("Blood request expiry run failed: {}", e.getMessage());
        }
    }
}
