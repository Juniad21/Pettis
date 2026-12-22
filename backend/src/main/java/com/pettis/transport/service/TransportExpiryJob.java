// Scheduled job that closes ride requests nobody accepted.
// Feature: Pet Transport.
package com.pettis.transport.service;

import com.pettis.transport.model.TransportStatus;
import com.pettis.transport.repository.TransportRequestRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every 30 minutes, marks transport requests that are still REQUESTED after their pickup time as EXPIRED, so they
 * leave the board and stop counting toward the owner's open requests. Scheduling is already enabled by
 * SchedulingConfig. Errors are logged; the next run tries again.
 */
@Component
public class TransportExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(TransportExpiryJob.class);

    private final TransportRequestRepository requests;

    public TransportExpiryJob(TransportRequestRepository requests) {
        this.requests = requests;
    }

    // ===== IMPORTANT: scheduled job, every 30 minutes =====
    @Scheduled(fixedDelay = 30 * 60 * 1000L, initialDelay = 60 * 1000L)
    @Transactional
    public void expireOverdue() {
        try {
            int n = requests.expireOverdue(TransportStatus.REQUESTED, TransportStatus.EXPIRED, Instant.now());
            if (n > 0) {
                log.info("Marked {} overdue transport request(s) as expired", n);
            }
        } catch (RuntimeException e) {
            log.warn("Transport expiry run failed: {}", e.getMessage());
        }
    }
}
