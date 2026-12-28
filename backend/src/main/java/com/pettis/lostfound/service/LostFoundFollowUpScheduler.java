// Daily job that checks on pets still missing after some days.
// Feature: Lost and Found.
package com.pettis.lostfound.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.lostfound.dto.PetReportDtos.WeatherAdvice;
import com.pettis.lostfound.dto.PetSightingDtos.FollowUpRunResult;
import com.pettis.lostfound.external.LostFoundWeatherService;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.model.PetSighting;
import com.pettis.lostfound.repository.LostFoundFollowUpRepository;
import com.pettis.lostfound.repository.LostFoundScanReadRepository;
import com.pettis.lostfound.repository.PetSightingRepository;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.ScanAlert;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * "No new sightings" reminder for missing pets (QR + Lost &amp; Found link). Runs daily at 09:00 app time by
 * default, the same way as the Stage 2 ReminderScheduler (cron property + app.timezone zone).
 * A reminder goes to an OPEN missing report when the report, its latest scan and its latest sighting are all
 * older than lostfound.followup.days (default 3), and the last reminder (if any) is also that old. Resolved
 * reports are never reminded. One failure never stops the others.
 */
@Component
public class LostFoundFollowUpScheduler {

    private static final Logger log = LoggerFactory.getLogger(LostFoundFollowUpScheduler.class);
    /** A manual "send me a reminder now" is refused if one was sent this recently. */
    static final Duration MANUAL_COOLDOWN = Duration.ofMinutes(1);

    private final LostFoundFollowUpRepository followUps;
    private final LostFoundScanReadRepository scans;
    private final PetSightingRepository sightings;
    private final NotificationService notifications;
    private final LostFoundWeatherService weather;
    private final AppProperties props;
    private final LostFoundLinkProperties linkProps;
    private final Supplier<Instant> clock;

    @Autowired
    public LostFoundFollowUpScheduler(LostFoundFollowUpRepository followUps, LostFoundScanReadRepository scans,
                                      PetSightingRepository sightings, NotificationService notifications,
                                      LostFoundWeatherService weather, AppProperties props,
                                      LostFoundLinkProperties linkProps) {
        this(followUps, scans, sightings, notifications, weather, props, linkProps, Instant::now);
    }

    /** For tests: a fake clock. */
    public LostFoundFollowUpScheduler(LostFoundFollowUpRepository followUps, LostFoundScanReadRepository scans,
                                      PetSightingRepository sightings, NotificationService notifications,
                                      LostFoundWeatherService weather, AppProperties props,
                                      LostFoundLinkProperties linkProps, Supplier<Instant> clock) {
        this.followUps = followUps;
        this.scans = scans;
        this.sightings = sightings;
        this.notifications = notifications;
        this.weather = weather;
        this.props = props;
        this.linkProps = linkProps;
        this.clock = clock;
    }

    // MODIFY: the time is lostfound.followup.cron in application.properties (second minute hour day month weekday),
    //   the number of quiet days is lostfound.followup.days.
    // ===== IMPORTANT: scheduled job, every day at 09:00 unless lostfound.followup.cron says otherwise =====
    @Scheduled(cron = "${lostfound.followup.cron:0 0 9 * * *}", zone = "${app.timezone:Asia/Dhaka}")
    public void sendDueFollowUps() {
        try {
            FollowUpRunResult result = runForAll();
            log.info("Lost & Found follow-up check finished: {}", result.message());
        } catch (Exception e) {
            log.warn("Lost & Found follow-up check failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Every due OPEN missing report of every user. */
    public FollowUpRunResult runForAll() {
        Instant now = clock.get();
        int days = days();
        List<PetReport> candidates = followUps.findByTypeAndStatusCreatedBefore(PetReportType.MISSING,
                PetReportStatus.OPEN, now.minus(Duration.ofDays(days)));
        return process(candidates, now, days, false);
    }

    /**
     * POST /api/lost-found/follow-up/run. Without reportId: the same rules as the daily job, but only for the
     * user's own reports. With reportId (the "Send me a follow-up reminder now" button): that one OPEN missing
     * report of the user gets a reminder now, at most once a minute. Someone else's report: 404.
     */
    public FollowUpRunResult runForUser(User user, Long reportId) {
        Instant now = clock.get();
        List<PetReport> own = followUps.findByReporterAndTypeAndStatus(user, PetReportType.MISSING,
                PetReportStatus.OPEN);
        if (reportId == null) {
            return process(own, now, days(), false);
        }
        PetReport r = own.stream().filter(x -> Objects.equals(x.getId(), reportId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Open missing report not found"));
        if (r.getLastFollowUpAt() != null && r.getLastFollowUpAt().isAfter(now.minus(MANUAL_COOLDOWN))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "A reminder was sent less than a minute ago. Check your ntfy app.");
        }
        return process(List.of(r), now, days(), true);
    }

    private FollowUpRunResult process(List<PetReport> candidates, Instant now, int days, boolean force) {
        int sent = 0;
        int skipped = 0;
        int failed = 0;
        for (PetReport r : candidates) {
            try {
                if (r.getType() != PetReportType.MISSING || r.getStatus() != PetReportStatus.OPEN) {
                    skipped++;
                    continue;
                }
                Instant latest = latestActivity(r);
                if (!force && !isDue(r.getCreatedAt(), latest, r.getLastFollowUpAt(), now, days)) {
                    skipped++;
                    continue;
                }
                if (sendReminder(r, latest, now)) {
                    followUps.markFollowedUp(r.getId(), now);
                    r.setLastFollowUpAt(now);
                    sent++;
                } else {
                    failed++;
                }
            } catch (Exception e) {
                failed++;
                log.warn("Follow-up reminder failed for report {}: {}", r.getId(), e.getClass().getSimpleName());
            }
        }
        String message = candidates.isEmpty() ? "No open missing reports to check."
                : sent + " reminder" + (sent == 1 ? "" : "s") + " sent, " + skipped + " not due"
                        + (failed > 0 ? ", " + failed + " failed" : "") + ".";
        return new FollowUpRunResult(candidates.size(), sent, skipped, failed, message);
    }

    /**
     * Due when the report, its latest activity and its last reminder are all at least `days` days old.
     * (Pure, unit tested.)
     */
    public static boolean isDue(Instant createdAt, Instant latestActivity, Instant lastFollowUpAt, Instant now,
                                int days) {
        Instant cutoff = now.minus(Duration.ofDays(days));
        if (createdAt == null || createdAt.isAfter(cutoff)) {
            return false;
        }
        if (latestActivity != null && latestActivity.isAfter(cutoff)) {
            return false;
        }
        return lastFollowUpAt == null || !lastFollowUpAt.isAfter(cutoff);
    }

    /** Newest of: the report's creation, the pet's latest scan and the pet's latest sighting. */
    Instant latestActivity(PetReport r) {
        Instant latest = r.getCreatedAt();
        if (r.getPetId() != null) {
            Instant scan = scans.findFirstByPetIdOrderByScannedAtDesc(r.getPetId()).map(ScanAlert::getScannedAt)
                    .orElse(null);
            Instant seen = sightings.findFirstByPetIdOrderByCreatedAtDesc(r.getPetId())
                    .map(PetSighting::getCreatedAt).orElse(null);
            latest = max(latest, max(scan, seen));
        }
        return latest;
    }

    private boolean sendReminder(PetReport r, Instant latest, Instant now) {
        String pet = r.getPetName() == null || r.getPetName().isBlank() ? "your pet" : r.getPetName().trim();
        long quietDays = latest == null ? 0 : Math.max(0, Duration.between(latest, now).toDays());
        String titleName = LostFoundScanLinkService.asciiTitle(pet, "your pet");
        String title = quietDays >= 1
                ? "No new sightings for " + titleName + " in " + quietDays + (quietDays == 1 ? " day" : " days")
                : "Keep searching for " + titleName;
        String level = searchLevel(r);
        String link = frontendUrl() + "/lost-found/" + r.getId();
        String body = reminderBody(pet, quietDays, r.getLocationText(), level, link);
        if (center != null) {
            return center.alert(r.getReporter(), NotificationType.LOST_FOUND_UPDATE, title, body,
                    "/lost-found/" + r.getId(), null, "mag,paw_prints");
        }
        return notifications.send(r.getReporter().getNtfyTopic(), title, body, link, "mag,paw_prints");
    }

    /** The reminder text with short, practical tips (pure, unit tested). level may be null. */
    public static String reminderBody(String pet, long quietDays, String area, String level, String link) {
        StringBuilder b = new StringBuilder();
        if (quietDays >= 1) {
            b.append(pet).append(" has had no new scans or sightings for ").append(quietDays)
                    .append(quietDays == 1 ? " day" : " days").append(". Do not give up, many pets come home after weeks.");
        } else {
            b.append("Here is your reminder for ").append(pet).append(". Do not give up, many pets come home after weeks.");
        }
        b.append("\n- Share the report again in local groups: ").append(link);
        b.append("\n- Call or visit nearby shelters and vets with a photo.");
        b.append("\n- Put up posters with a photo and your phone");
        if (area != null && !area.isBlank()) {
            b.append(" around ").append(area.trim());
        }
        b.append('.');
        b.append("\n- Search at quiet times (dawn and dusk) and call ").append(pet).append("'s name softly.");
        if (level != null) {
            b.append("\nSearch conditions right now: ").append(level).append('.');
        }
        return b.toString();
    }

    /** GOOD / CAUTION / POOR from Open-Meteo, or null when weather is unavailable (never throws). */
    private String searchLevel(PetReport r) {
        try {
            WeatherAdvice w = weather.forReport(r.getLatitude(), r.getLongitude(), r.getLocationText());
            return w != null && w.available() && w.level() != null ? w.level().name() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private int days() {
        return Math.max(1, linkProps.getFollowup().getDays());
    }

    private String frontendUrl() {
        return PublicLinks.base(props);
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    private static Instant max(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.isAfter(b) ? a : b;
    }
}
