// Lost and found reports and the match score between them.
// Feature: Lost and Found.
// FLOW: PetReportController -> a method here -> PetReportRepository -> toResponse (detail) or toSummary (list) -> JSON.
package com.pettis.lostfound.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.lostfound.dto.PetReportDtos.*;
import com.pettis.lostfound.exception.PetReportFieldException;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.repository.PetReportRepository;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.repository.PetRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lost &amp; Found Pets (Module 2). Anyone logged in can search and view reports; only the reporter can edit,
 * delete or resolve one (anyone else gets 404). The matching and compare logic are static and unit tested.
 */
@Service
public class PetReportService {

    public static final int MAX_OPEN_REPORTS = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int DEFAULT_PAGE_SIZE = 12;
    public static final int MATCH_THRESHOLD = 30;
    public static final int MAX_MATCHES = 5;
    /** How many candidates are scored per report, newest first. */
    static final int MATCH_CANDIDATES = 300;
    /** Upper bound of rows loaded for a "near me" search (distance is computed in Java). */
    static final int NEAR_SCAN_LIMIT = 2000;

    // ---- Match score weights (sum = 100). Unknown optional parts are left out and the score is rescaled. ----
    // MODIFY: how much each part counts for "Possible matches"
    public static final int W_COLOR = 25;
    public static final int W_DATE = 20;
    public static final int W_BREED = 15;
    public static final int W_DISTANCE = 15;
    public static final int W_SIZE = 10;
    public static final int W_KEYWORDS = 10;
    public static final int W_GENDER = 5;
    /** Found within this many days of last seen gets full date points; zero after MATCH_MAX_DAYS. */
    public static final int MATCH_FULL_DAYS = 7;
    public static final int MATCH_MAX_DAYS = 60;
    public static final double DIST_FULL_KM = 5;
    public static final double DIST_ZERO_KM = 50;

    private final PetReportRepository reports;
    private final PetRepository pets;
    private final AppProperties props;

    public PetReportService(PetReportRepository reports, PetRepository pets, AppProperties props) {
        this.reports = reports;
        this.pets = pets;
        this.props = props;
    }

    // ---------- CRUD ----------

    // Limit -> copy the form -> only one open missing report per pet -> save -> tell people with similar reports
    @Transactional
    public PetReportResponse create(User user, PetReportRequest req) {
        if (reports.countByReporterAndStatus(user, PetReportStatus.OPEN) >= MAX_OPEN_REPORTS) {
            throw ApiException.badRequest("You already have " + MAX_OPEN_REPORTS
                    + " open reports. Mark one as reunited or delete one before adding another.");
        }
        PetReport r = new PetReport();
        r.setReporter(user);
        apply(r, user, req);
        ensureOnlyOpenMissing(r);
        PetReport saved = reports.save(r);
        notifyMatches(user, saved);
        return toResponse(saved, user);
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    /** A new report that looks like someone else's: both people hear about it (bell, push and email). */
    private void notifyMatches(User user, PetReport report) {
        if (center == null) {
            return;
        }
        try {
            List<MatchResult> found = findMatches(user, report.getId());
            if (found.isEmpty()) {
                return;
            }
            String species = report.getSpecies().toLowerCase(Locale.ROOT);
            Long reportId = report.getId();
            NotificationCenter.afterCommit(() -> center.alert(user, NotificationType.LOST_FOUND_UPDATE,
                    "We found " + found.size() + " possible " + (found.size() == 1 ? "match" : "matches"),
                    "Your " + species + " report looks like " + (found.size() == 1 ? "another report" : "other reports")
                            + " on Pettis. Open it to compare.",
                    "/lost-found/" + reportId, null, "mag,paw_prints"));
            found.stream().limit(3).forEach(m -> {
                PetReport other = findAny(m.report().id());
                User reporter = other.getReporter();
                if (reporter.getId().equals(user.getId())) {
                    return;
                }
                reporter.getNtfyTopic(); // loaded while the session is open
                String path = "/lost-found/" + other.getId();
                NotificationCenter.afterCommit(() -> center.alert(reporter, NotificationType.LOST_FOUND_UPDATE,
                        "A possible match for your " + species + " report",
                        "Someone just posted a report that looks like yours. Open it to compare.", path, null,
                        "mag,paw_prints"));
            });
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PetReportService.class)
                    .warn("Match notification skipped: {}", e.getClass().getSimpleName());
        }
    }

    // findOwn answers 404 when the report belongs to someone else
    @Transactional
    public PetReportResponse update(User user, Long id, PetReportRequest req) {
        PetReport r = findOwn(user, id);
        apply(r, user, req);
        ensureOnlyOpenMissing(r);
        return toResponse(reports.save(r), user);
    }

    @Transactional
    public void delete(User user, Long id) {
        reports.delete(findOwn(user, id));
    }

    /** resolved=true marks the pet as reunited; false reopens it (subject to the open-report limit). */
    @Transactional
    public PetReportResponse setResolved(User user, Long id, boolean resolved) {
        return setResolved(user, id, resolved, null, null);
    }

    /**
     * QR link: same as above, and also records why it was resolved and an optional note. Reopening clears
     * resolvedAt, the reason and the note. The caller (LostFoundScanLinkService) picks the default reason.
     */
    @Transactional
    public PetReportResponse setResolved(User user, Long id, boolean resolved, LostFoundResolvedReason reason,
                                         String note) {
        PetReport r = findOwn(user, id);
        if (resolved) {
            if (r.getStatus() != PetReportStatus.RESOLVED) {
                r.setStatus(PetReportStatus.RESOLVED);
                r.setResolvedAt(Instant.now());
            }
            if (reason != null) {
                r.setResolvedReason(reason);
            }
            if (note != null) {
                r.setResolvedNote(blankToNull(note));
            }
        } else if (r.getStatus() != PetReportStatus.OPEN) {
            if (reports.countByReporterAndStatus(user, PetReportStatus.OPEN) >= MAX_OPEN_REPORTS) {
                throw ApiException.badRequest("You already have " + MAX_OPEN_REPORTS
                        + " open reports. Resolve or delete one before reopening this report.");
            }
            r.setStatus(PetReportStatus.OPEN);
            r.setResolvedAt(null);
            r.setResolvedReason(null);
            r.setResolvedNote(null);
            ensureOnlyOpenMissing(r);
        }
        return toResponse(reports.save(r), user);
    }

    /**
     * QR link: a pet can have only one OPEN missing report, so the QR page always points at one report.
     * Throws 400 on the petId field naming the existing report. Only queries when the report is an open
     * MISSING report for one of the user's pets.
     */
    void ensureOnlyOpenMissing(PetReport r) {
        if (r.getPetId() == null || r.getType() != PetReportType.MISSING || r.getStatus() != PetReportStatus.OPEN) {
            return;
        }
        for (PetReport other : reports.findByPetIdAndTypeAndStatusOrderByCreatedAtDesc(r.getPetId(),
                PetReportType.MISSING, PetReportStatus.OPEN)) {
            if (!Objects.equals(other.getId(), r.getId())) {
                throw new PetReportFieldException("petId",
                        OPEN_MISSING_EXISTS + " (report #" + other.getId() + ")");
            }
        }
    }

    public static final String OPEN_MISSING_EXISTS = "This pet already has an open missing report";

    /** Whole days from the last-seen date (or creation) to resolvedAt, in the app timezone. Null while open. */
    public static Long daysMissing(PetReport r, ZoneId zone) {
        if (r.getResolvedAt() == null) {
            return null;
        }
        LocalDate start = r.getEventDate() != null ? r.getEventDate()
                : r.getCreatedAt() != null ? r.getCreatedAt().atZone(zone).toLocalDate() : null;
        if (start == null) {
            return null;
        }
        return Math.max(0, ChronoUnit.DAYS.between(start, r.getResolvedAt().atZone(zone).toLocalDate()));
    }

    @Transactional(readOnly = true)
    public PetReportResponse get(User user, Long id) {
        return toResponse(findAny(id), user);
    }

    // MODIFY: a new list copies this method, for example with one more filter:
    //   @Transactional(readOnly = true)
    //   public List<PetReportSummary> myOpen(User user) {
    //       return reports.findByReporterAndStatusOrderByCreatedAtDesc(user, PetReportStatus.OPEN).stream()
    //               .map(r -> toSummary(r, user, null)).toList();
    //   }
    @Transactional(readOnly = true)
    public List<PetReportSummary> mine(User user) {
        return reports.findMine(user).stream().map(r -> toSummary(r, user, null)).toList();
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    /** Loads a report the user reported, or 404 (also for someone else's report). */
    public PetReport findOwn(User user, Long id) {
        return reports.findByIdAndReporter(id, user)
                .orElseThrow(() -> ApiException.notFound("Report not found"));
    }

    public PetReport findAny(Long id) {
        return reports.findByIdWithReporter(id).orElseThrow(() -> ApiException.notFound("Report not found"));
    }

    private ZoneId appZone() {
        return props.timezone() == null || props.timezone().isBlank() ? ZoneId.of("UTC") : ZoneId.of(props.timezone());
    }

    public LocalDate today() {
        return LocalDate.now(ZoneId.of(props.timezone()));
    }

    // Request DTO -> entity, used by create and update. MODIFY: a new field is one line:  r.setReward(req.reward());
    private void apply(PetReport r, User user, PetReportRequest req) {
        validate(req, today());
        if (req.petId() != null) {
            // Read-only use of the pets table: the pet must be one of the reporter's own
            pets.findByIdAndOwner(req.petId(), user)
                    .orElseThrow(() -> new PetReportFieldException("petId", "Choose one of your own pets"));
        }
        r.setType(req.type());
        r.setPetId(req.petId());
        r.setPetName(blankToNull(req.petName()));
        r.setSpecies(req.species().trim());
        r.setBreed(blankToNull(req.breed()));
        r.setColor(req.color().trim());
        r.setSizeLabel(req.sizeLabel());
        r.setGender(req.gender() == null ? PetReportGender.UNKNOWN : req.gender());
        r.setApproxAgeYears(req.approxAgeYears());
        r.setDescription(req.description().trim());
        r.setDistinguishingMarks(blankToNull(req.distinguishingMarks()));
        r.setPhotoUrl(blankToNull(req.photoUrl()));
        r.setEventDate(req.eventDate());
        r.setLocationText(req.locationText().trim());
        r.setLatitude(req.latitude());
        r.setLongitude(req.longitude());
        r.setContactName(req.contactName().trim());
        r.setContactPhone(req.contactPhone().trim());
        r.setContactEmail(blankToNull(req.contactEmail()));
    }

    /** Rules bean validation cannot express. Throws a 400 tied to the field. */
    public static void validate(PetReportRequest req, LocalDate today) {
        // MODIFY: a rule with today's date or with two fields goes here. Rules for one field are annotations in PetReportDtos.
        if (req.eventDate() != null && req.eventDate().isAfter(today)) {
            throw new PetReportFieldException("eventDate", "The date cannot be in the future");
        }
        if ((req.latitude() == null) != (req.longitude() == null)) {
            throw new PetReportFieldException(req.latitude() == null ? "latitude" : "longitude",
                    "Give both latitude and longitude, or neither");
        }
        if (req.latitude() != null && (req.latitude() < -90 || req.latitude() > 90)) {
            throw new PetReportFieldException("latitude", "Latitude must be between -90 and 90");
        }
        if (req.longitude() != null && (req.longitude() < -180 || req.longitude() > 180)) {
            throw new PetReportFieldException("longitude", "Longitude must be between -180 and 180");
        }
    }

    // ---------- Search ----------

    public record SearchFilters(String type, String species, String status, String q, LocalDate eventDateFrom,
                                Double nearLat, Double nearLng, Double radiusKm, String sort, Integer page,
                                Integer size) {}

    @Transactional(readOnly = true)
    public PetReportPage search(User user, SearchFilters f) {
        PetReportType type = parseEnum(PetReportType.class, f.type(), "type");
        String statusText = f.status() == null || f.status().isBlank() ? "OPEN" : f.status().trim();
        PetReportStatus status = "ALL".equalsIgnoreCase(statusText) ? null
                : parseEnum(PetReportStatus.class, statusText, "status");
        int page = f.page() == null ? 0 : Math.max(0, f.page());
        int size = f.size() == null ? DEFAULT_PAGE_SIZE : Math.max(1, Math.min(MAX_PAGE_SIZE, f.size()));

        boolean near = f.nearLat() != null || f.nearLng() != null;
        if (near && (f.nearLat() == null || f.nearLng() == null)) {
            throw ApiException.badRequest("Give both nearLat and nearLng for a 'near me' search");
        }
        if (near && (Math.abs(f.nearLat()) > 90 || Math.abs(f.nearLng()) > 180)) {
            throw ApiException.badRequest("Your location is out of range");
        }
        double radius = f.radiusKm() == null ? 10 : f.radiusKm();
        if (near && (radius <= 0 || radius > 200)) {
            throw ApiException.badRequest("Radius must be between 1 and 200 km");
        }

        Specification<PetReport> spec = buildSpec(type, status, f.species(), f.q(), f.eventDateFrom(),
                near ? new double[] {f.nearLat(), f.nearLng(), radius} : null);
        Sort newest = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

        if (!near) {
            Page<PetReport> result = reports.findAll(spec, PageRequest.of(page, size, newest));
            List<PetReportSummary> items = result.getContent().stream().map(r -> toSummary(r, user, null)).toList();
            return new PetReportPage(items, page, size, result.getTotalElements(), result.getTotalPages());
        }

        // Near me: the database narrows by a bounding box, then the exact haversine distance filters and sorts
        List<PetReport> boxed = reports.findAll(spec, PageRequest.of(0, NEAR_SCAN_LIMIT, newest)).getContent();
        record Hit(PetReport report, double km) {}
        List<Hit> hits = new ArrayList<>();
        for (PetReport r : boxed) {
            double km = haversineKm(f.nearLat(), f.nearLng(), r.getLatitude(), r.getLongitude());
            if (km <= radius) {
                hits.add(new Hit(r, km));
            }
        }
        if ("nearest".equalsIgnoreCase(f.sort())) {
            hits.sort(Comparator.comparingDouble(Hit::km));
        }
        int from = Math.min(page * size, hits.size());
        int to = Math.min(from + size, hits.size());
        List<PetReportSummary> items = hits.subList(from, to).stream()
                .map(h -> toSummary(h.report(), user, round1(h.km()))).toList();
        int totalPages = (hits.size() + size - 1) / size;
        return new PetReportPage(items, page, size, hits.size(), totalPages);
    }

    /** box = {lat, lng, radiusKm} or null. Reports without coordinates are excluded from a near search. */
    static Specification<PetReport> buildSpec(PetReportType type, PetReportStatus status, String species,
                                              String q, LocalDate from, double[] box) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (type != null) {
                p.add(cb.equal(root.get("type"), type));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            // MODIFY: a new filter is one more p.add(...), plus a value in SearchFilters and a @RequestParam in the controller
            if (species != null && !species.isBlank()) {
                p.add(cb.equal(cb.lower(root.<String>get("species")), species.trim().toLowerCase(Locale.ROOT)));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.<String>get("petName")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("breed")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("color")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("description")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("locationText")), like, '\\')));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("eventDate"), from));
            }
            if (box != null) {
                double latDelta = box[2] / 111.0;
                p.add(cb.isNotNull(root.get("latitude")));
                p.add(cb.isNotNull(root.get("longitude")));
                p.add(cb.between(root.<Double>get("latitude"), box[0] - latDelta, box[0] + latDelta));
                double cos = Math.cos(Math.toRadians(box[0]));
                if (cos > 0.05) { // skip the longitude box near the poles
                    double lngDelta = box[2] / (111.0 * cos);
                    p.add(cb.between(root.<Double>get("longitude"), box[1] - lngDelta, box[1] + lngDelta));
                }
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }

    // ---------- Matches and compare ----------

    @Transactional(readOnly = true)
    public List<MatchResult> findMatches(User user, Long id) {
        PetReport report = findAny(id);
        PetReportType opposite = report.getType() == PetReportType.MISSING ? PetReportType.FOUND : PetReportType.MISSING;
        List<PetReport> candidates = reports.findMatchCandidates(opposite, PetReportStatus.OPEN, report.getSpecies(),
                report.getId(), PageRequest.of(0, MATCH_CANDIDATES));
        List<MatchResult> out = new ArrayList<>();
        for (PetReport c : candidates) {
            MatchScore s = scoreMatch(report, c);
            if (s.score() >= MATCH_THRESHOLD) {
                Double km = report.hasCoordinates() && c.hasCoordinates()
                        ? round1(haversineKm(report.getLatitude(), report.getLongitude(), c.getLatitude(), c.getLongitude()))
                        : null;
                out.add(new MatchResult(toSummary(c, user, km), s.score(), s.reasons()));
            }
        }
        out.sort(Comparator.comparingInt(MatchResult::score).reversed());
        return out.size() > MAX_MATCHES ? List.copyOf(out.subList(0, MAX_MATCHES)) : out;
    }

    @Transactional(readOnly = true)
    public CompareResponse compare(User user, List<Long> ids) {
        if (ids == null || ids.size() < 2 || ids.size() > 3) {
            throw ApiException.badRequest("Choose 2 or 3 reports to compare");
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw ApiException.badRequest("Choose different reports to compare");
        }
        Map<Long, PetReport> byId = reports.findAllById(ids).stream()
                .collect(Collectors.toMap(PetReport::getId, r -> r));
        List<PetReport> ordered = new ArrayList<>();
        for (Long id : ids) {
            PetReport r = byId.get(id);
            if (r == null) {
                throw ApiException.notFound("Report " + id + " not found");
            }
            ordered.add(r);
        }
        return new CompareResponse(ordered.stream().map(r -> toSummary(r, user, null)).toList(), compareFields(ordered));
    }

    // ---------- Mapping ----------

    // Entity -> response DTO. MODIFY: pass r.getReward() in the same position as in PetReportResponse.
    public PetReportResponse toResponse(PetReport r, User user) {
        return new PetReportResponse(r.getId(), r.getType(), r.getStatus(), r.getPetId(), r.getPetName(),
                r.getSpecies(), r.getBreed(), r.getColor(), r.getSizeLabel(), r.getGender(), r.getApproxAgeYears(),
                r.getDescription(), r.getDistinguishingMarks(), UploadUrls.current(r.getPhotoUrl()), r.getEventDate(),
                r.getLocationText(), r.getLatitude(), r.getLongitude(), r.getContactName(), r.getContactPhone(),
                r.getContactEmail(), r.getReporter().getFullName(), isMine(r, user), r.getCreatedAt(),
                r.getUpdatedAt(), r.getResolvedAt(), r.getResolvedReason(), r.getResolvedNote(),
                daysMissing(r, appZone()));
    }

    public static PetReportSummary toSummary(PetReport r, User user, Double distanceKm) {
        boolean contact = notBlank(r.getContactPhone()) || notBlank(r.getContactEmail());
        return new PetReportSummary(r.getId(), r.getType(), r.getStatus(), r.getPetName(), r.getSpecies(),
                r.getBreed(), r.getColor(), r.getSizeLabel(), r.getGender(), UploadUrls.current(r.getPhotoUrl()), r.getEventDate(),
                r.getLocationText(), preview(r.getDescription(), 140), distanceKm, maskPhone(r.getContactPhone()),
                contact, isMine(r, user), r.getCreatedAt(), r.getResolvedAt());
    }

    /** Uses only the reporter id, which a lazy proxy returns without a database call. */
    static boolean isMine(PetReport r, User user) {
        return user != null && r.getReporter() != null && Objects.equals(r.getReporter().getId(), user.getId());
    }

    // ---------- Pure helpers (unit tested) ----------

    /** Great-circle distance in km (mean Earth radius 6371 km). */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * "+880 1712 345345" becomes "+880 17** ***345": keeps the first few digits and the last 3, masks the rest,
     * and keeps spaces and symbols. Short numbers keep only the last 2 digits. Null for no phone.
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.trim();
        int digits = (int) trimmed.chars().filter(Character::isDigit).count();
        int keepStart;
        int keepEnd;
        if (digits < 7) {
            keepStart = 0;
            keepEnd = Math.min(2, digits);
        } else {
            keepEnd = 3;
            keepStart = Math.max(0, Math.min(5, digits - keepEnd - 5)); // at least 5 digits stay hidden
        }
        StringBuilder sb = new StringBuilder();
        int seen = 0;
        for (char ch : trimmed.toCharArray()) {
            if (Character.isDigit(ch)) {
                seen++;
                sb.append(seen <= keepStart || seen > digits - keepEnd ? ch : '*');
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    public record MatchScore(int score, List<String> reasons) {}

    private static final Set<String> STOP_WORDS = Set.of("and", "with", "the", "a", "an", "of", "on", "in", "at",
            "to", "is", "was", "has", "have", "very", "some", "his", "her", "its", "from", "near", "this", "that",
            "for", "little", "bit", "mix", "mixed", "light", "dark", "color", "colour", "colored", "coloured",
            "pet", "dog", "cat", "she", "he", "it", "when", "last", "seen", "found", "lost", "missing");
    private static final Map<String, String> COLOR_SYNONYMS = Map.of("gray", "grey", "gold", "golden",
            "ginger", "orange", "tan", "brown", "chocolate", "brown", "blonde", "golden", "tricolour", "tricolor");

    // ===== IMPORTANT: scoring, how likely two reports are the same pet =====
    /**
     * Explainable score 0..100 for whether two reports describe the same pet. Different species is always 0.
     * Weights: color 25, date 20, breed 15, distance 15, size 10, keywords 10, gender 5. Color, date and keywords
     * always count; breed, size, gender and distance count only when both reports know them (otherwise neutral),
     * and the total is rescaled to 0..100 over the parts that counted.
     */
    public static MatchScore scoreMatch(PetReport a, PetReport b) {
        List<String> reasons = new ArrayList<>();
        if (a.getSpecies() == null || b.getSpecies() == null
                || !a.getSpecies().trim().equalsIgnoreCase(b.getSpecies().trim())) {
            return new MatchScore(0, List.of("Different species"));
        }
        double earned = 0;
        double possible = 0;

        // Color: share of the smaller color set that both mention
        Set<String> ca = colorTokens(a.getColor());
        Set<String> cb = colorTokens(b.getColor());
        possible += W_COLOR;
        Set<String> sharedColors = intersect(ca, cb);
        if (!sharedColors.isEmpty()) {
            double overlap = (double) sharedColors.size() / Math.max(1, Math.min(ca.size(), cb.size()));
            earned += W_COLOR * overlap;
            reasons.add((overlap >= 1 ? "Same color: " : "Similar color: ") + String.join(", ", sharedColors));
        } else if (!ca.isEmpty() && !cb.isEmpty()) {
            reasons.add("Different color");
        }

        // Breed: only when both name a real breed
        String ba = normalizeBreed(a.getBreed());
        String bb = normalizeBreed(b.getBreed());
        if (ba != null && bb != null) {
            possible += W_BREED;
            if (ba.equals(bb)) {
                earned += W_BREED;
                reasons.add("Same breed: " + b.getBreed().trim());
            } else {
                Set<String> shared = intersect(words(ba), words(bb));
                if (!shared.isEmpty()) {
                    earned += W_BREED / 2.0;
                    reasons.add("Similar breed: " + String.join(", ", shared));
                }
            }
        }

        // Size: same = full, neighbouring size = partial
        if (a.getSizeLabel() != null && b.getSizeLabel() != null) {
            possible += W_SIZE;
            int diff = Math.abs(a.getSizeLabel().ordinal() - b.getSizeLabel().ordinal());
            if (diff == 0) {
                earned += W_SIZE;
                reasons.add("Same size: " + a.getSizeLabel().name().toLowerCase(Locale.ROOT));
            } else if (diff == 1) {
                earned += W_SIZE * 0.4;
            }
        }

        // Gender: UNKNOWN on either side is neutral (not counted)
        if (known(a.getGender()) && known(b.getGender())) {
            possible += W_GENDER;
            if (a.getGender() == b.getGender()) {
                earned += W_GENDER;
                reasons.add("Same gender: " + a.getGender().name().toLowerCase(Locale.ROOT));
            } else {
                reasons.add("Different gender");
            }
        }

        // Date: the found date must be on or after the last-seen date, within MATCH_MAX_DAYS
        possible += W_DATE;
        PetReport missing = a.getType() == PetReportType.MISSING ? a : b;
        PetReport found = missing == a ? b : a;
        if (missing.getEventDate() != null && found.getEventDate() != null) {
            long days = ChronoUnit.DAYS.between(missing.getEventDate(), found.getEventDate());
            if (days < 0) {
                reasons.add("Found " + (-days) + (days == -1 ? " day" : " days") + " before it went missing");
            } else if (days <= MATCH_MAX_DAYS) {
                double factor = days <= MATCH_FULL_DAYS ? 1
                        : 1 - (double) (days - MATCH_FULL_DAYS) / (MATCH_MAX_DAYS - MATCH_FULL_DAYS);
                earned += W_DATE * factor;
                reasons.add(days == 0 ? "Found the same day it was last seen"
                        : "Found " + days + (days == 1 ? " day" : " days") + " after last seen");
            } else {
                reasons.add("Found more than " + MATCH_MAX_DAYS + " days after last seen");
            }
        }

        // Distance: skipped when either report has no coordinates
        if (a.hasCoordinates() && b.hasCoordinates()) {
            possible += W_DISTANCE;
            double km = haversineKm(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
            double factor = km <= DIST_FULL_KM ? 1 : km >= DIST_ZERO_KM ? 0
                    : 1 - (km - DIST_FULL_KM) / (DIST_ZERO_KM - DIST_FULL_KM);
            earned += W_DISTANCE * factor;
            reasons.add(String.format(Locale.ROOT, "%.1f km apart", km));
        }

        // Keywords shared by description and distinguishing marks (3 shared words = full points)
        possible += W_KEYWORDS;
        Set<String> shared = intersect(keywords(a), keywords(b));
        if (!shared.isEmpty()) {
            earned += W_KEYWORDS * Math.min(1.0, shared.size() / 3.0);
            reasons.add("Shared details: " + shared.stream().sorted().limit(5).collect(Collectors.joining(", ")));
        }

        int score = (int) Math.round(100.0 * earned / possible);
        return new MatchScore(Math.max(0, Math.min(100, score)), List.copyOf(reasons));
    }

    /** Side-by-side rows for 2-3 reports. A row is UNKNOWN when any report lacks the value. */
    public static List<CompareField> compareFields(List<PetReport> rs) {
        List<CompareField> rows = new ArrayList<>();
        rows.add(row("type", "Report type", rs, r -> r.getType().name()));
        rows.add(row("species", "Species", rs, PetReport::getSpecies));
        rows.add(row("breed", "Breed", rs, PetReport::getBreed));
        List<String> colors = rs.stream().map(PetReport::getColor).toList();
        rows.add(new CompareField("color", "Color", colors, colorFlag(colors)));
        rows.add(row("sizeLabel", "Size", rs, r -> r.getSizeLabel() == null ? null : r.getSizeLabel().name()));
        rows.add(row("gender", "Gender", rs,
                r -> known(r.getGender()) ? r.getGender().name() : null));
        rows.add(row("approxAgeYears", "Approx. age", rs,
                r -> r.getApproxAgeYears() == null ? null : String.valueOf(r.getApproxAgeYears())));
        rows.add(row("petName", "Name", rs, PetReport::getPetName));
        List<String> dates = rs.stream().map(r -> r.getEventDate() == null ? null : r.getEventDate().toString()).toList();
        rows.add(new CompareField("eventDate", "Date seen / found", dates, dateFlag(rs)));
        rows.add(new CompareField("locationText", "Location", rs.stream().map(PetReport::getLocationText).toList(),
                locationFlag(rs)));
        rows.add(row("distinguishingMarks", "Distinguishing marks", rs, PetReport::getDistinguishingMarks));
        return rows;
    }

    /** MATCH when every value is known and equal (ignoring case and spaces), DIFFERENT otherwise. */
    public static CompareFlag flagFor(List<String> values) {
        if (values.stream().anyMatch(v -> v == null || v.isBlank())) {
            return CompareFlag.UNKNOWN;
        }
        long distinct = values.stream().map(v -> v.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")).distinct().count();
        return distinct == 1 ? CompareFlag.MATCH : CompareFlag.DIFFERENT;
    }

    // ---------- private helpers ----------

    private static CompareField row(String field, String label, List<PetReport> rs,
                                    java.util.function.Function<PetReport, String> get) {
        List<String> values = rs.stream().map(get).map(PetReportService::blankToNull).toList();
        return new CompareField(field, label, values, flagFor(values));
    }

    /** Colors match when every report shares at least one color word ("brown and white" vs "brown"). */
    private static CompareFlag colorFlag(List<String> colors) {
        if (colors.stream().anyMatch(c -> c == null || c.isBlank())) {
            return CompareFlag.UNKNOWN;
        }
        Set<String> common = null;
        for (String c : colors) {
            Set<String> t = colorTokens(c);
            common = common == null ? new HashSet<>(t) : intersect(common, t);
        }
        return common != null && !common.isEmpty() ? CompareFlag.MATCH : CompareFlag.DIFFERENT;
    }

    /** Dates match when all fall within MATCH_FULL_DAYS of each other. */
    private static CompareFlag dateFlag(List<PetReport> rs) {
        if (rs.stream().anyMatch(r -> r.getEventDate() == null)) {
            return CompareFlag.UNKNOWN;
        }
        LocalDate min = rs.stream().map(PetReport::getEventDate).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate max = rs.stream().map(PetReport::getEventDate).max(Comparator.naturalOrder()).orElseThrow();
        return ChronoUnit.DAYS.between(min, max) <= MATCH_FULL_DAYS ? CompareFlag.MATCH : CompareFlag.DIFFERENT;
    }

    /** With coordinates on all reports: MATCH within DIST_FULL_KM of each other. Otherwise plain text compare. */
    private static CompareFlag locationFlag(List<PetReport> rs) {
        if (rs.stream().allMatch(PetReport::hasCoordinates)) {
            for (int i = 0; i < rs.size(); i++) {
                for (int j = i + 1; j < rs.size(); j++) {
                    PetReport x = rs.get(i);
                    PetReport y = rs.get(j);
                    if (haversineKm(x.getLatitude(), x.getLongitude(), y.getLatitude(), y.getLongitude()) > DIST_FULL_KM) {
                        return CompareFlag.DIFFERENT;
                    }
                }
            }
            return CompareFlag.MATCH;
        }
        return flagFor(rs.stream().map(PetReport::getLocationText).toList());
    }

    static Set<String> colorTokens(String color) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : words(color)) {
            if (!STOP_WORDS.contains(w)) {
                out.add(COLOR_SYNONYMS.getOrDefault(w, w));
            }
        }
        return out;
    }

    private static Set<String> keywords(PetReport r) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : words((r.getDescription() == null ? "" : r.getDescription()) + " "
                + (r.getDistinguishingMarks() == null ? "" : r.getDistinguishingMarks()))) {
            if (w.length() >= 4 && !STOP_WORDS.contains(w)) {
                out.add(w);
            }
        }
        return out;
    }

    private static Set<String> words(String s) {
        Set<String> out = new LinkedHashSet<>();
        if (s == null) {
            return out;
        }
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!w.isBlank()) {
                out.add(w);
            }
        }
        return out;
    }

    private static String normalizeBreed(String breed) {
        if (breed == null || breed.isBlank()) {
            return null;
        }
        String b = breed.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return Set.of("unknown", "mixed", "mix", "mixed breed", "local", "deshi", "not sure", "n/a").contains(b) ? null : b;
    }

    private static Set<String> intersect(Set<String> a, Set<String> b) {
        Set<String> out = new LinkedHashSet<>(a);
        out.retainAll(b);
        return out;
    }

    private static boolean known(PetReportGender g) {
        return g != null && g != PetReportGender.UNKNOWN;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String name) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.trim())) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Unknown " + name + ": " + value.trim());
        }
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String preview(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max - 1).trim() + "…";
    }

    static Double round1(double km) {
        return Math.round(km * 10) / 10.0;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
