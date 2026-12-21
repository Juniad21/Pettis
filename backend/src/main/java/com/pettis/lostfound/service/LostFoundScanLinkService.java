// Connects tag scans with lost reports.
// Feature: Lost and Found.
package com.pettis.lostfound.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.LostFoundSightingRateLimiter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.lostfound.dto.PetReportDtos.PetReportResponse;
import com.pettis.lostfound.dto.PetReportDtos.ResolveRequest;
import com.pettis.lostfound.dto.PetSightingDtos.ActivityEvent;
import com.pettis.lostfound.dto.PetSightingDtos.ActivityType;
import com.pettis.lostfound.dto.PetSightingDtos.SightingRequest;
import com.pettis.lostfound.dto.PetSightingDtos.TagMissingStatus;
import com.pettis.lostfound.exception.PetSightingValidationException;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.model.PetSighting;
import com.pettis.lostfound.repository.LostFoundFollowUpRepository;
import com.pettis.lostfound.repository.LostFoundScanReadRepository;
import com.pettis.lostfound.repository.PetReportRepository;
import com.pettis.lostfound.repository.PetSightingRepository;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.petid.repository.PetRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Links the Smart Pet ID QR scan (Module 1) with Lost &amp; Found (Module 2).
 * <ul>
 *   <li>Public: is the pet behind this tag missing? A finder can send a message ("sighting"), no login.</li>
 *   <li>Owner: one activity timeline per missing report (scans, sightings, created, found), the MISSING badge,
 *       and resolving with a reason.</li>
 * </ul>
 * Scan records are only READ (LostFoundScanReadRepository); ScanService and the scan flow are not changed.
 * Nothing here logs a phone number, an email or an IP address.
 */
@Service
public class LostFoundScanLinkService {

    private static final Logger log = LoggerFactory.getLogger(LostFoundScanLinkService.class);

    public static final int MAX_MESSAGE = 500;
    public static final int MAX_NAME = 100;
    public static final int MAX_PHONE = 30;
    public static final int MAX_EMAIL = 150;
    public static final int MAX_LOCATION = 200;
    public static final int MAX_NOTE = 300;
    static final int MAX_TAG = 40;
    public static final String TAG_NOT_FOUND = "This pet tag was not found";

    private static final Pattern PHONE = Pattern.compile("^[0-9+()\\-\\s.]*$");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    /** Control characters except newline, plus bidi overrides that could disguise text. */
    private static final Pattern CONTROL_KEEP_NL = Pattern.compile("[\\p{Cc}&&[^\\n]]|[\\u202A-\\u202E\\u2066-\\u2069]");
    private static final Pattern CONTROL_ALL = Pattern.compile("\\p{Cc}|[\\u202A-\\u202E\\u2066-\\u2069]");

    private final PetRepository pets;
    private final PetReportRepository reports;
    private final PetReportService reportService;
    private final PetSightingRepository sightings;
    private final LostFoundScanReadRepository scans;
    private final LostFoundFollowUpRepository followUps;
    private final NotificationService notifications;
    private final AppProperties props;
    private final LostFoundLinkProperties linkProps;
    private final Supplier<Instant> clock;
    private final LostFoundSightingRateLimiter limiter;

    @Autowired
    public LostFoundScanLinkService(PetRepository pets, PetReportRepository reports, PetReportService reportService,
                                    PetSightingRepository sightings, LostFoundScanReadRepository scans,
                                    LostFoundFollowUpRepository followUps, NotificationService notifications,
                                    AppProperties props, LostFoundLinkProperties linkProps) {
        this(pets, reports, reportService, sightings, scans, followUps, notifications, props, linkProps,
                Instant::now);
    }

    /** For tests: a fake clock (also drives the rate limiter). */
    public LostFoundScanLinkService(PetRepository pets, PetReportRepository reports, PetReportService reportService,
                                    PetSightingRepository sightings, LostFoundScanReadRepository scans,
                                    LostFoundFollowUpRepository followUps, NotificationService notifications,
                                    AppProperties props, LostFoundLinkProperties linkProps,
                                    Supplier<Instant> clock) {
        this.pets = pets;
        this.reports = reports;
        this.reportService = reportService;
        this.sightings = sightings;
        this.scans = scans;
        this.followUps = followUps;
        this.notifications = notifications;
        this.props = props;
        this.linkProps = linkProps;
        this.clock = clock;
        this.limiter = new LostFoundSightingRateLimiter(clock);
    }

    // ---------- Public (finder) side ----------

    /**
     * Missing status for the public QR page. Unknown tag: 404 with the same generic message as the QR page.
     * Returns only what the public page already shows (the pet's name) plus, while an OPEN missing report
     * exists, its photo, description, last-seen date and area. Never the owner's email or the report's contact.
     */
    @Transactional(readOnly = true)
    public TagMissingStatus missingStatusByTag(String tagCode) {
        Pet pet = findPet(tagCode);
        return openMissingReport(pet)
                .map(r -> new TagMissingStatus(true, r.getId(), pet.getName(),
                        UploadUrls.current(r.getPhotoUrl() != null ? r.getPhotoUrl() : pet.getPhotoUrl()), r.getDescription(),
                        r.getEventDate(), r.getLocationText()))
                .orElseGet(() -> new TagMissingStatus(false, null, pet.getName(), null, null, null, null));
    }

    /**
     * Saves a finder's message and notifies the owner. Order: honeypot (silently ignored, returns false),
     * validation (400 with field errors), rate limit (429), tag lookup (404). A notification failure is only
     * logged. Not one transaction on purpose: the ntfy call happens after the sighting is saved.
     *
     * @return true when the sighting was saved, false when the honeypot was filled (nothing happened)
     */
    public boolean submitSighting(String tagCode, SightingRequest req, String clientIp) {
        if (req != null && req.website() != null && !req.website().isBlank()) {
            log.info("Sighting ignored: honeypot field was filled");
            return false;
        }
        CleanSighting c = validate(req);
        String ipHash = hashIp(linkProps.getIpSalt(), clientIp);
        String tag = normalizeTag(tagCode);
        String limited = limiter.tryAcquire(ipHash, tag == null ? "" : tag);
        if (limited != null) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, limited);
        }
        Pet pet = findPet(tagCode);
        PetReport open = openMissingReport(pet).orElse(null);

        PetSighting s = new PetSighting();
        s.setPetId(pet.getId());
        s.setReportId(open == null ? null : open.getId());
        s.setTagCode(pet.getTagCode());
        s.setFinderName(c.finderName());
        s.setFinderPhone(c.finderPhone());
        s.setFinderEmail(c.finderEmail());
        s.setMessage(c.message());
        s.setLatitude(c.latitude());
        s.setLongitude(c.longitude());
        s.setLocationText(c.locationText());
        s.setClientIpHash(ipHash);
        s.setSeenByOwner(false);
        s.setCreatedAt(clock.get());
        sightings.save(s);

        notifyOwner(pet, open, c);
        return true;
    }

    private void notifyOwner(Pet pet, PetReport open, CleanSighting c) {
        try {
            String name = asciiTitle(pet.getName(), "your pet");
            String title = open != null ? "Someone found " + name + "!" : "Someone reports seeing " + name;
            String path = open != null ? "/lost-found/" + open.getId() + "#activity" : "/dashboard";
            String tags = open != null ? "rotating_light,dog" : "dog,speech_balloon";
            boolean sent = center != null
                    ? center.alert(pet.getOwner(), NotificationType.LOST_FOUND_UPDATE, title,
                            sightingBody(c, open != null), path, null, tags)
                    : notifications.send(pet.getOwner().getNtfyTopic(), title, sightingBody(c, open != null),
                            PublicLinks.page(props, path), tags);
            if (!sent) {
                log.warn("Sighting notification was not delivered for pet {}", pet.getId());
            }
        } catch (RuntimeException e) {
            log.warn("Sighting notification failed for pet {}: {}", pet.getId(), e.getClass().getSimpleName());
        }
    }

    /** Push body: the message, the area and a plain Google Maps link. Contact details stay in the app. */
    static String sightingBody(CleanSighting c, boolean missing) {
        StringBuilder b = new StringBuilder();
        b.append('"').append(c.message()).append('"');
        if (c.locationText() != null) {
            b.append("\nWhere: ").append(c.locationText());
        }
        String map = mapsLink(c.latitude(), c.longitude());
        if (map != null) {
            b.append("\nMap: ").append(map);
        }
        if (c.finderName() != null) {
            b.append("\nFrom: ").append(c.finderName());
        }
        boolean contact = c.finderPhone() != null || c.finderEmail() != null;
        b.append(missing
                ? "\nOpen the missing report's Activity tab" + (contact ? " for their contact details." : ".")
                : "\nOpen Pettis" + (contact ? " for their contact details." : "."));
        return b.toString();
    }

    // ---------- Owner side ----------

    /**
     * The owner's timeline for one report, newest first: REPORT_CREATED, SCAN (the pet's tag scans from the
     * report's creation on), SIGHTING (finder messages for the pet) and FOUND. For a resolved report, scans
     * and sightings after it was resolved are left out. Opening it marks the sightings as seen (the response
     * still shows which were new). Someone else's report: 404.
     */
    @Transactional
    public List<ActivityEvent> activity(Long reportId, User user) {
        PetReport r = reportService.findOwn(user, reportId);
        Instant from = r.getCreatedAt() == null ? Instant.EPOCH : r.getCreatedAt();
        Instant until = r.getStatus() == PetReportStatus.RESOLVED ? r.getResolvedAt() : null;

        List<ScanAlert> scanList = r.getPetId() == null ? List.of()
                : scans.findTop200ByPetIdAndScannedAtGreaterThanEqualOrderByScannedAtDesc(r.getPetId(), from);
        List<PetSighting> sightingList = r.getPetId() != null
                ? sightings.findTop200ByPetIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(r.getPetId(), from)
                : sightings.findTop200ByReportIdOrderByCreatedAtDesc(r.getId());

        List<ActivityEvent> events = buildActivity(r, scanList, sightingList, until, appZone());

        List<PetSighting> unseen = new ArrayList<>();
        for (PetSighting s : sightingList) {
            if (!s.isSeenByOwner() && (until == null || !s.getCreatedAt().isAfter(until))) {
                s.setSeenByOwner(true);
                unseen.add(s);
            }
        }
        if (!unseen.isEmpty()) {
            sightings.saveAll(unseen);
        }
        return events;
    }

    /** Merges and sorts the timeline (pure, unit tested). Only events of this report's pet are passed in. */
    public static List<ActivityEvent> buildActivity(PetReport r, List<ScanAlert> scanList,
                                                    List<PetSighting> sightingList, Instant until, ZoneId zone) {
        List<ActivityEvent> out = new ArrayList<>();
        out.add(new ActivityEvent(ActivityType.REPORT_CREATED, r.getCreatedAt(), r.getLocationText(),
                r.getLatitude(), r.getLongitude(), null, null, null, null, null, null, null));
        for (ScanAlert a : scanList) {
            if (until != null && a.getScannedAt().isAfter(until)) {
                continue;
            }
            out.add(new ActivityEvent(ActivityType.SCAN, a.getScannedAt(), null, a.getLatitude(), a.getLongitude(),
                    null, null, null, null, null, null, null));
        }
        for (PetSighting s : sightingList) {
            if (until != null && s.getCreatedAt().isAfter(until)) {
                continue;
            }
            out.add(new ActivityEvent(ActivityType.SIGHTING, s.getCreatedAt(), s.getLocationText(), s.getLatitude(),
                    s.getLongitude(), s.getFinderName(), s.getFinderPhone(), s.getFinderEmail(), s.getMessage(),
                    s.isSeenByOwner(), null, null));
        }
        if (r.getStatus() == PetReportStatus.RESOLVED && r.getResolvedAt() != null) {
            out.add(new ActivityEvent(ActivityType.FOUND, r.getResolvedAt(), null, null, null, null, null, null,
                    r.getResolvedNote(), null, r.getResolvedReason(), PetReportService.daysMissing(r, zone)));
        }
        // Newest first; on the same instant FOUND comes first and REPORT_CREATED last
        out.sort(Comparator.comparing(ActivityEvent::at, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(e -> switch (e.type()) {
                    case FOUND -> 0;
                    case SIGHTING -> 1;
                    case SCAN -> 2;
                    case REPORT_CREATED -> 3;
                }));
        return out;
    }

    /** Ids of the user's pets that have an OPEN missing report (for the MISSING badge on pet cards). */
    @Transactional(readOnly = true)
    public List<Long> missingPetIds(User user) {
        return followUps.findPetIdsByReporterAndTypeAndStatus(user, PetReportType.MISSING, PetReportStatus.OPEN);
    }

    /** The id of the user's OPEN missing report for one of their pets (the badge's link). Otherwise 404. */
    @Transactional(readOnly = true)
    public Long openMissingReportId(User user, Long petId) {
        return reports.findByPetIdAndTypeAndStatusOrderByCreatedAtDesc(petId, PetReportType.MISSING,
                        PetReportStatus.OPEN).stream()
                .filter(r -> r.getReporter() != null && Objects.equals(r.getReporter().getId(), user.getId()))
                .map(PetReport::getId)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("This pet has no open missing report"));
    }

    /**
     * PATCH /reports/{id}/resolved with an optional reason and note. Without a reason, resolving a MISSING
     * report defaults to FOUND_VIA_QR_SCAN when the tag was scanned or a finder wrote in after the report was
     * created, otherwise FOUND_OTHER_WAY. Reopening clears resolvedAt, the reason and the note. Only the
     * reporter can do this (anyone else: 404). A scan alone never resolves a report.
     */
    @Transactional
    public PetReportResponse resolve(User user, Long id, ResolveRequest req) {
        boolean resolved = Boolean.TRUE.equals(req.resolved());
        LostFoundResolvedReason reason = req.reason();
        String note = req.note() == null ? null : cleanLine(req.note());
        if (note != null && note.length() > MAX_NOTE) {
            throw ApiException.badRequest("Note must be at most " + MAX_NOTE + " characters");
        }
        if (resolved) {
            PetReport r = reportService.findOwn(user, id); // 404 for someone else's report
            if (reason == null && r.getType() == PetReportType.MISSING && r.getStatus() != PetReportStatus.RESOLVED) {
                reason = defaultResolvedReason(r);
            }
        }
        return reportService.setResolved(user, id, resolved, resolved ? reason : null, resolved ? note : null);
    }

    LostFoundResolvedReason defaultResolvedReason(PetReport r) {
        if (r.getPetId() != null && r.getCreatedAt() != null
                && (scans.existsByPetIdAndScannedAtGreaterThanEqual(r.getPetId(), r.getCreatedAt())
                || sightings.existsByPetIdAndCreatedAtGreaterThanEqual(r.getPetId(), r.getCreatedAt()))) {
            return LostFoundResolvedReason.FOUND_VIA_QR_SCAN;
        }
        return LostFoundResolvedReason.FOUND_OTHER_WAY;
    }

    // ---------- helpers ----------

    private Pet findPet(String tagCode) {
        String tag = normalizeTag(tagCode);
        if (tag == null) {
            throw ApiException.notFound(TAG_NOT_FOUND);
        }
        return pets.findByTagCodeWithOwner(tag).orElseThrow(() -> ApiException.notFound(TAG_NOT_FOUND));
    }

    /** The pet's newest OPEN missing report, only if it was filed by the pet's owner. */
    private Optional<PetReport> openMissingReport(Pet pet) {
        Long ownerId = pet.getOwner() == null ? null : pet.getOwner().getId();
        return reports.findByPetIdAndTypeAndStatusOrderByCreatedAtDesc(pet.getId(), PetReportType.MISSING,
                        PetReportStatus.OPEN).stream()
                .filter(r -> r.getReporter() != null && Objects.equals(r.getReporter().getId(), ownerId))
                .findFirst();
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    private ZoneId appZone() {
        return props.timezone() == null || props.timezone().isBlank() ? ZoneId.of("UTC") : ZoneId.of(props.timezone());
    }

    static String normalizeTag(String tagCode) {
        if (tagCode == null || tagCode.isBlank()) {
            return null;
        }
        String t = tagCode.trim().toUpperCase(Locale.ROOT);
        return t.length() > MAX_TAG ? null : t;
    }

    /** Cleaned, validated sighting. */
    public record CleanSighting(String message, String finderName, String finderPhone, String finderEmail,
                                Double latitude, Double longitude, String locationText) {}

    /** Plain-text cleaning plus length and format checks. All problems are returned at once (400). */
    public static CleanSighting validate(SightingRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (req == null) {
            errors.put("message", "Write a short message for the owner");
            throw new PetSightingValidationException(errors);
        }
        String message = cleanText(req.message());
        String name = blankToNull(cleanLine(req.finderName()));
        String phone = blankToNull(cleanLine(req.finderPhone()));
        String email = blankToNull(cleanLine(req.finderEmail()));
        String location = blankToNull(cleanLine(req.locationText()));

        if (message == null || message.isBlank()) {
            errors.put("message", "Write a short message for the owner");
        } else if (message.length() > MAX_MESSAGE) {
            errors.put("message", "Message must be at most " + MAX_MESSAGE + " characters");
        }
        if (name != null && name.length() > MAX_NAME) {
            errors.put("finderName", "Name must be at most " + MAX_NAME + " characters");
        }
        if (phone != null && (phone.length() > MAX_PHONE || phone.chars().filter(Character::isDigit).count() < 5
                || !PHONE.matcher(phone).matches())) {
            errors.put("finderPhone", "Enter a valid phone number (digits, spaces, + - ( ) only)");
        }
        if (email != null && (email.length() > MAX_EMAIL || !EMAIL.matcher(email).matches())) {
            errors.put("finderEmail", "Enter a valid email address");
        }
        if (location != null && location.length() > MAX_LOCATION) {
            errors.put("locationText", "Location must be at most " + MAX_LOCATION + " characters");
        }
        Double lat = req.latitude();
        Double lng = req.longitude();
        if ((lat == null) != (lng == null)) {
            errors.put(lat == null ? "latitude" : "longitude", "Give both latitude and longitude, or neither");
        } else if (lat != null && (!Double.isFinite(lat) || Math.abs(lat) > 90)) {
            errors.put("latitude", "Latitude must be between -90 and 90");
        } else if (lng != null && (!Double.isFinite(lng) || Math.abs(lng) > 180)) {
            errors.put("longitude", "Longitude must be between -180 and 180");
        }
        if (!errors.isEmpty()) {
            throw new PetSightingValidationException(errors);
        }
        return new CleanSighting(message, name, phone, email, lat, lng, location);
    }

    /** Multi-line plain text: drops control characters (keeps newlines), at most one blank line in a row. */
    static String cleanText(String s) {
        if (s == null) {
            return null;
        }
        String t = s.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
        t = CONTROL_KEEP_NL.matcher(t).replaceAll("");
        return t.replaceAll("\n{3,}", "\n\n").trim();
    }

    /** One line of plain text: drops all control characters, collapses whitespace. */
    static String cleanLine(String s) {
        if (s == null) {
            return null;
        }
        return CONTROL_ALL.matcher(s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '))
                .replaceAll("").replaceAll(" {2,}", " ").trim();
    }

    /** Hex SHA-256 of salt + "|" + IP. Used only as a rate-limit key; the raw IP is never stored. */
    public static String hashIp(String salt, String ip) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(((salt == null ? "" : salt) + "|" + (ip == null ? "unknown" : ip.trim()))
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** First X-Forwarded-For value (the app runs behind a Cloudflare tunnel), otherwise the socket address. */
    public static String resolveClientIp(String forwardedFor, String remoteAddr) {
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String first = forwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first.length() > 100 ? first.substring(0, 100) : first;
            }
        }
        return remoteAddr;
    }

    /** Plain https://www.google.com/maps?q=lat,lng link, or null without coordinates. */
    public static String mapsLink(Double lat, Double lng) {
        if (lat == null || lng == null) {
            return null;
        }
        return String.format(Locale.ROOT, "https://www.google.com/maps?q=%.6f,%.6f", lat, lng);
    }

    /** ntfy titles travel in an HTTP header, so they must be ASCII. Non-ASCII names fall back to a phrase. */
    public static String asciiTitle(String name, String fallback) {
        if (name == null) {
            return fallback;
        }
        String ascii = name.replaceAll("[^\\x20-\\x7E]", "").replaceAll(" {2,}", " ").trim();
        return ascii.isEmpty() ? fallback : ascii;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
