// Shapes for scans, alerts and the dashboard.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.dto;

import com.pettis.petid.model.AlertStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public final class AlertDtos {
    private AlertDtos() {}

    // One row of "Recent scans". MODIFY: a new field also needs its value in ScanService.toResponse, in the same order.
    public record AlertResponse(Long id, Long petId, String petName, String petPhotoUrl, Instant scannedAt,
                                Double latitude, Double longitude, AlertStatus status, boolean notified) {}

    public record StatusRequest(@NotNull(message = "Status is required") AlertStatus status) {}

    /** Result of a public scan: the finder page uses it to show "owner has been alerted at ...". */
    public record ScanResult(Instant scannedAt, boolean alertsEnabled, boolean ownerNotified, boolean duplicate) {}

    public record LocationRequest(
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}

    public record DashboardSummary(long petCount, long scansThisMonth, long newAlerts, boolean notificationsActive) {}

    public record TestNotificationResponse(boolean sent, String message) {}
}
