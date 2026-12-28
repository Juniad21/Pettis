// Scan alerts, dashboard numbers and the test push.
// Feature: Smart Pet ID and scan alerts.
// FLOW: DashboardPage.js (every 10 seconds) and ScanAlertsPanel.js -> this controller -> ScanService -> table scan_alerts.
package com.pettis.petid.controller;

import com.pettis.auth.model.User;
import com.pettis.petid.dto.AlertDtos.*;
import com.pettis.petid.service.ScanService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AlertController {

    private final ScanService scans;

    public AlertController(ScanService scans) {
        this.scans = scans;
    }

    @GetMapping("/alerts")
    public List<AlertResponse> recent(@AuthenticationPrincipal User user,
                                      @RequestParam(defaultValue = "10") int limit) {
        return scans.recent(user, limit);
    }

    // The "Mark as seen" and "Resolve" buttons. Body: {"status": "SEEN"}.
    @PatchMapping("/alerts/{id}/status")
    public AlertResponse updateStatus(@AuthenticationPrincipal User user, @PathVariable Long id,
                                      @Valid @RequestBody StatusRequest req) {
        return scans.updateStatus(user, id, req.status());
    }

    @GetMapping("/dashboard/summary")
    public DashboardSummary summary(@AuthenticationPrincipal User user) {
        return scans.summary(user);
    }

    @PostMapping("/notifications/test")
    public TestNotificationResponse testNotification(@AuthenticationPrincipal User user) {
        return scans.sendTest(user);
    }
}
