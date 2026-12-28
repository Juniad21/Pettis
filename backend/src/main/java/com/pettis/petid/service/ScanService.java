// Saves a tag scan and tells the owner at once.
// Feature: Smart Pet ID and scan alerts.
// FLOW: PublicPetController (finder) and AlertController (owner) -> this service -> table scan_alerts and notifications.
package com.pettis.petid.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.dto.AlertDtos.*;
import com.pettis.petid.dto.PetDtos.PublicPetResponse;
import com.pettis.petid.model.AlertStatus;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.repository.ScanAlertRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScanService {

    private final PetRepository pets;
    private final ScanAlertRepository alerts;
    private final NotificationService notifications;
    private final AppProperties props;
    private final DateTimeFormatter timeFormat =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);

    public ScanService(PetRepository pets, ScanAlertRepository alerts, NotificationService notifications,
                       AppProperties props) {
        this.pets = pets;
        this.alerts = alerts;
        this.notifications = notifications;
        this.props = props;
    }

    private NotificationCenter center;

    @Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    /** Bell, phone push and email in one call. Returns whether the phone push was delivered. */
    private boolean tellOwner(User owner, String title, String message, String clickUrl, String tags) {
        if (center != null) {
            return center.alert(owner, NotificationType.PET_SCANNED, title, message, "/dashboard", clickUrl, tags);
        }
        return notifications.send(owner.getNtfyTopic(), title, message, PublicLinks.page(props, clickUrl), tags);
    }

    // ---------- public (finder) side ----------

    @Transactional(readOnly = true)
    public PublicPetResponse publicInfo(String tagCode) {
        Pet p = findByTag(tagCode);
        return new PublicPetResponse(p.getName(), p.getSpecies(), p.getBreed(), p.getAgeYears(), UploadUrls.current(p.getPhotoUrl()),
                p.getTagCode(), p.getOwnerName(), p.getOwnerPhone(), p.getCareNotes(), p.isAlertsEnabled());
    }

    // ===== IMPORTANT: notification fan-out, tells the owner that the tag was scanned =====
    /** Records a scan and instantly notifies the owner through ntfy. Rapid repeats are merged. */
    @Transactional
    public ScanResult recordScan(String tagCode, String userAgent) {
        Pet pet = findByTag(tagCode);
        Instant now = Instant.now();

        // 1. A second scan within a few seconds (app.scan.debounce-seconds) counts as the same scan
        Optional<ScanAlert> last = alerts.findFirstByPetOrderByScannedAtDesc(pet);
        if (last.isPresent()
                && Duration.between(last.get().getScannedAt(), now).getSeconds() < props.scan().debounceSeconds()) {
            ScanAlert a = last.get();
            return new ScanResult(a.getScannedAt(), pet.isAlertsEnabled(), a.isNotified(), true);
        }

        // 2. A new row for table scan_alerts
        ScanAlert alert = new ScanAlert();
        alert.setPet(pet);
        alert.setScannedAt(now);
        alert.setStatus(AlertStatus.NEW);
        alert.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), 300)));

        // 3. Tell the owner, only when alerts are on for this pet. MODIFY: the alert text is the message below.
        boolean notified = false;
        if (pet.isAlertsEnabled()) {
            String message = pet.getName() + "'s Smart Pet ID (" + pet.getTagCode() + ") was just scanned on "
                    + format(now) + ". Tap to open your dashboard.";
            notified = tellOwner(pet.getOwner(), pet.getName() + "'s tag was just scanned", message, "/dashboard",
                    "dog,bell");
        }
        alert.setNotified(notified);
        alerts.save(alert);
        return new ScanResult(now, pet.isAlertsEnabled(), notified, false);
    }

    /** Finder tapped "Share my location": attach it to the latest scan and send a follow-up alert. */
    @Transactional
    public void attachLocation(String tagCode, LocationRequest req) {
        Pet pet = findByTag(tagCode);
        ScanAlert alert = alerts.findFirstByPetOrderByScannedAtDesc(pet)
                .orElseThrow(() -> ApiException.badRequest("No scan found for this tag yet"));
        alert.setLatitude(req.latitude());
        alert.setLongitude(req.longitude());
        alerts.save(alert);

        if (pet.isAlertsEnabled()) {
            tellOwner(pet.getOwner(), pet.getName() + "'s location was shared",
                    "Someone with " + pet.getName() + "'s tag shared their location. Tap to open the map.",
                    PublicLinks.map(req.latitude(), req.longitude()), "round_pushpin");
        }
    }

    // ---------- owner side ----------

    @Transactional(readOnly = true)
    public List<AlertResponse> recent(User owner, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        return alerts.findRecentByOwner(owner, PageRequest.of(0, size)).stream().map(this::toResponse).toList();
    }

    @Transactional
    public AlertResponse updateStatus(User owner, Long alertId, AlertStatus status) {
        ScanAlert alert = alerts.findByIdAndPetOwner(alertId, owner)
                .orElseThrow(() -> ApiException.notFound("Alert not found"));
        alert.setStatus(status);
        return toResponse(alerts.save(alert));
    }

    // The four numbers on the dashboard. MODIFY: a new number goes here, in DashboardSummary and in a StatCard of DashboardPage.js.
    @Transactional(readOnly = true)
    public DashboardSummary summary(User owner) {
        ZonedDateTime monthStart = ZonedDateTime.now(ZoneId.of(props.timezone()))
                .withDayOfMonth(1).toLocalDate().atStartOfDay(ZoneId.of(props.timezone()));
        return new DashboardSummary(
                pets.countByOwner(owner),
                alerts.countByOwnerSince(owner, monthStart.toInstant()),
                alerts.countByOwnerAndStatus(owner, AlertStatus.NEW),
                pets.countByOwnerAndAlertsEnabledTrue(owner) > 0);
    }

    @Transactional(readOnly = true)
    public TestNotificationResponse sendTest(User owner) {
        boolean sent = notifications.send(owner.getNtfyTopic(), "Pettis test alert",
                "Hi " + owner.getFullName() + "! Scan alerts are connected. You will get a message like this "
                        + "every time one of your pet tags is scanned.",
                PublicLinks.page(props, "/dashboard"), "white_check_mark,paw_prints");
        return new TestNotificationResponse(sent, sent
                ? "Test alert sent. Check your ntfy app or browser tab."
                : "Could not reach ntfy right now. Check your internet connection and NTFY settings.");
    }

    private Pet findByTag(String tagCode) {
        return pets.findByTagCodeWithOwner(tagCode.trim().toUpperCase())
                .orElseThrow(() -> ApiException.notFound("This pet tag was not found"));
    }

    private String format(Instant t) {
        return timeFormat.format(t.atZone(ZoneId.of(props.timezone()))) + " (" + props.timezone() + ")";
    }

    private AlertResponse toResponse(ScanAlert a) {
        return new AlertResponse(a.getId(), a.getPet().getId(), a.getPet().getName(), UploadUrls.current(a.getPet().getPhotoUrl()),
                a.getScannedAt(), a.getLatitude(), a.getLongitude(), a.getStatus(), a.isNotified());
    }
}
