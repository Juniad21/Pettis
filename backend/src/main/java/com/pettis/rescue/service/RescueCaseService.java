// Rescue cases; the first volunteer to claim one gets it.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.RescueRateLimiter;
import com.pettis.common.ratelimit.RescueRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.model.RescueAccessLog;
import com.pettis.rescue.model.RescueCase;
import com.pettis.rescue.model.RescueResolution;
import com.pettis.rescue.model.RescueSource;
import com.pettis.rescue.model.RescueStatus;
import com.pettis.rescue.model.RescueUpdate;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerStatus;
import com.pettis.rescue.repository.RescueAccessLogRepository;
import com.pettis.rescue.repository.RescueCaseRepository;
import com.pettis.rescue.repository.RescueUpdateRepository;
import com.pettis.rescue.repository.VolunteerProfileRepository;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.repository.SosRequestRepository;
import com.pettis.sos.service.SosPrivacy;
import jakarta.persistence.OptimisticLockException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Rescue cases (Module 3, Pronoy): the volunteer case board, claiming (first volunteer wins through the @Version
 * lock), timeline updates, release and resolve; stray reports from any logged-in user; and cases opened from an SOS
 * request (read-only link, the SOS itself is never changed) or from a volunteer's QR tag scan.
 * <p>
 * A case's reporter, the owner of the linked SOS request and the owner of the linked pet are its stakeholders: they
 * can read it and are notified (RESCUE_UPDATE) on claim, update, resolve and release. Anyone else who is not a
 * volunteer gets a 404. Notifications never block an action; rate limits are checked last.
 */
@Service
public class RescueCaseService {

    public static final int MAX_ACTIVE_CASES = 3;
    public static final int MAX_NOTIFIED = 30;
    static final Set<RescueStatus> ACTIVE = EnumSet.of(RescueStatus.CLAIMED, RescueStatus.IN_PROGRESS);
    static final Set<RescueStatus> NOT_DONE = EnumSet.of(RescueStatus.OPEN, RescueStatus.CLAIMED,
            RescueStatus.IN_PROGRESS);
    static final String NOT_FOUND = "Rescue case not found";
    static final String TAKEN = "Another volunteer already took this case";
    private static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;

    private final RescueCaseRepository cases;
    private final RescueUpdateRepository updates;
    private final VolunteerProfileRepository volunteers;
    private final RescueAccessLogRepository accessLogs;
    private final SosRequestRepository sosRequests;
    private final PetRepository pets;
    private final PhotoStorageService photos;
    private final NotificationCenter notifications;
    private final RescueRateLimiter limiter;

    public RescueCaseService(RescueCaseRepository cases, RescueUpdateRepository updates,
                             VolunteerProfileRepository volunteers, RescueAccessLogRepository accessLogs,
                             SosRequestRepository sosRequests, PetRepository pets, PhotoStorageService photos,
                             NotificationCenter notifications, RescueRateLimiter limiter) {
        this.cases = cases;
        this.updates = updates;
        this.volunteers = volunteers;
        this.accessLogs = accessLogs;
        this.sosRequests = sosRequests;
        this.pets = pets;
        this.photos = photos;
        this.notifications = notifications;
        this.limiter = limiter;
    }

    // ---------- volunteer board ----------

    @Transactional(readOnly = true)
    public Paged<CaseView> board(User user, String status, String city, String source, Boolean mine, Double lat,
                                 Double lng, Integer page, Integer size) {
        RescueSupport.requireVolunteer(user);
        Map<String, String> problems = new LinkedHashMap<>();
        boolean onlyMine = Boolean.TRUE.equals(mine);
        Set<RescueStatus> statuses = onlyMine ? EnumSet.allOf(RescueStatus.class) : EnumSet.of(RescueStatus.OPEN);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) {
            RescueStatus s = RescueSupport.parseEnum(RescueStatus.class, status);
            if (s == null) {
                problems.put("status", "Unknown status");
            } else {
                statuses = EnumSet.of(s);
            }
        } else if (status != null && "ALL".equalsIgnoreCase(status.trim())) {
            statuses = EnumSet.allOf(RescueStatus.class);
        }
        Set<RescueSource> sources = EnumSet.allOf(RescueSource.class);
        if (source != null && !source.isBlank()) {
            RescueSource s = RescueSupport.parseEnum(RescueSource.class, source);
            if (s == null) {
                problems.put("source", "Source must be SOS_REQUEST, QR_SCAN or STRAY_REPORT");
            } else {
                sources = EnumSet.of(s);
            }
        }
        if (city != null && city.trim().length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        RescueSupport.checkCoordinates(lat, lng, "lat", "lng", problems);
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Page<RescueCase> found = onlyMine
                ? cases.findClaimedBy(user, statuses, pr)
                : cases.findBoard(statuses, sources, RescueSupport.like(city), pr);
        Double originLat = lat;
        Double originLng = lng;
        if (originLat == null) {
            VolunteerProfile p = volunteers.findByUserId(user.getId()).orElse(null);
            if (p != null) {
                originLat = p.getLatitude();
                originLng = p.getLongitude();
            }
        }
        Map<Long, String> petNames = petNames(found.getContent());
        Double oLat = originLat;
        Double oLng = originLng;
        List<CaseView> items = found.getContent().stream()
                .map(c -> toView(c, user, List.of(), petNames, oLat, oLng, false)).toList();
        return new Paged<>(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CaseView getForVolunteer(User user, Long id) {
        RescueSupport.requireVolunteer(user);
        RescueCase c = load(id);
        VolunteerProfile p = volunteers.findByUserId(user.getId()).orElse(null);
        return detail(c, user, p == null ? null : p.getLatitude(), p == null ? null : p.getLongitude());
    }

    // ===== IMPORTANT: the first volunteer to claim a case gets it =====
    /** First volunteer wins: the @Version check turns a lost race into a 409. */
    @Transactional
    public CaseView claim(User user, Long id) {
        RescueSupport.requireVolunteer(user);
        VolunteerProfile profile = requireProfile(user);
        if (profile.getStatus() == VolunteerStatus.OFFLINE) {
            throw ApiException.badRequest("You are offline. Set your status to available first.");
        }
        RescueCase c = load(id);
        if (ACTIVE.contains(c.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, TAKEN);
        }
        if (c.getStatus() != RescueStatus.OPEN) {
            throw ApiException.badRequest("This case is already closed");
        }
        long active = cases.countByClaimedByAndStatusIn(user, ACTIVE);
        if (active >= MAX_ACTIVE_CASES) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_ACTIVE_CASES
                    + " active cases. Resolve or release one first.");
        }
        c.setStatus(RescueStatus.CLAIMED);
        c.setClaimedBy(user);
        c.setClaimedAt(Instant.now());
        c = saveOrConflict(c, TAKEN);
        addUpdate(c, user, RescueSupport.firstName(user) + " claimed this case and is on it.", RescueStatus.CLAIMED);
        if (active + 1 >= MAX_ACTIVE_CASES && profile.getStatus() == VolunteerStatus.AVAILABLE) {
            profile.setStatus(VolunteerStatus.BUSY);
            volunteers.save(profile);
        }
        notifyStakeholders(c, user, "A volunteer took your rescue case",
                RescueSupport.firstName(user) + ", a Pettis volunteer, claimed the rescue case for the "
                        + c.getSpecies().toLowerCase(Locale.ROOT) + " near " + c.getAddress() + ".");
        return detail(c, user, null, null);
    }

    @Transactional
    public CaseView postUpdate(User user, Long id, CaseUpdateRequest req) {
        RescueSupport.requireVolunteer(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String text = RescueSupport.trim(req.text());
        if (text == null) {
            problems.put("text", "Write a short update");
        } else if (text.length() > 400) {
            problems.put("text", "Update must be at most 400 characters");
        }
        RescueStatus after = null;
        if (req.statusAfter() != null && !req.statusAfter().isBlank()) {
            after = RescueSupport.parseEnum(RescueStatus.class, req.statusAfter());
            if (after != RescueStatus.IN_PROGRESS && after != RescueStatus.RESOLVED) {
                problems.put("statusAfter", "Status can only change to in progress or resolved");
                after = null;
            }
        }
        RescueResolution resolution = null;
        if (after == RescueStatus.RESOLVED) {
            resolution = RescueSupport.parseEnum(RescueResolution.class, req.resolution());
            if (resolution == null) {
                problems.put("resolution", "Choose how the case was resolved");
            }
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        RescueCase c = load(id);
        if (!RescueSupport.same(c.getClaimedBy(), user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the volunteer who claimed this case can post updates");
        }
        if (!ACTIVE.contains(c.getStatus())) {
            throw ApiException.badRequest("This case is no longer active");
        }
        limiter.check(Action.RESCUE_UPDATE, user.getId());
        if (after != null) {
            c.setStatus(after);
            if (after == RescueStatus.RESOLVED) {
                c.setResolution(resolution);
            }
        }
        c.setUpdatedAt(Instant.now());
        c = saveOrConflict(c, "This case just changed. Refresh and try again.");
        addUpdate(c, user, text, after);
        if (after == RescueStatus.RESOLVED) {
            VolunteerProfile profile = volunteers.findByUserId(user.getId()).orElse(null);
            if (profile != null) {
                profile.setRescuesCompleted(profile.getRescuesCompleted() + 1);
                freeStatus(user, profile);
                volunteers.save(profile);
            }
        }
        String title = after == RescueStatus.RESOLVED ? "Rescue case resolved" : "New update on a rescue case";
        String body = RescueSupport.firstName(user) + ": " + text
                + (resolution == null ? "" : " (" + resolution.name().toLowerCase(Locale.ROOT).replace('_', ' ') + ")");
        notifyStakeholders(c, user, title, body);
        return detail(c, user, null, null);
    }

    @Transactional
    public CaseView release(User user, Long id) {
        RescueSupport.requireVolunteer(user);
        RescueCase c = load(id);
        if (!RescueSupport.same(c.getClaimedBy(), user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the volunteer who claimed this case can release it");
        }
        if (!ACTIVE.contains(c.getStatus())) {
            throw ApiException.badRequest("This case is no longer active");
        }
        c.setStatus(RescueStatus.OPEN);
        c.setClaimedBy(null);
        c.setClaimedAt(null);
        c = saveOrConflict(c, "This case just changed. Refresh and try again.");
        addUpdate(c, user, RescueSupport.firstName(user) + " released the case so another volunteer can take it.",
                RescueStatus.OPEN);
        volunteers.findByUserId(user.getId()).ifPresent(p -> {
            freeStatus(user, p);
            volunteers.save(p);
        });
        notifyStakeholders(c, user, "Rescue case is open again",
                "The volunteer released the case. It is back on the board for other volunteers.");
        return detail(c, user, null, null);
    }

    // ---------- cases from SOS and QR scans ----------

    /** Read-only link to the SOS: its status and offers are never changed. An active case is reused. */
    @Transactional
    public CaseView createFromSos(User user, Long sosId) {
        RescueSupport.requireVolunteer(user);
        SosRequest sos = sosRequests.findBoardItem(sosId).orElseThrow(() -> ApiException.notFound("SOS request not found"));
        if (RescueSupport.same(sos.getOwner(), user)) {
            throw ApiException.badRequest("This is your own SOS request");
        }
        if (sos.getStatus() != SosStatus.OPEN && sos.getStatus() != SosStatus.ACKNOWLEDGED) {
            throw ApiException.badRequest("This SOS request is no longer active");
        }
        List<RescueCase> existing = cases.findForSos(List.of(sosId), NOT_DONE);
        if (!existing.isEmpty()) {
            return detail(existing.get(0), user, null, null);
        }
        limiter.check(Action.RESCUE_CASE, user.getId());
        RescueCase c = new RescueCase();
        c.setReporter(user);
        c.setSource(RescueSource.SOS_REQUEST);
        c.setSosRequestId(sos.getId());
        c.setSpecies(clip(sos.getSpecies(), 40));
        String description = sos.getDescription() == null ? "" : sos.getDescription().trim();
        c.setDescription(clip(description.length() < 10 ? "SOS for " + sos.getPetName() + ": " + description
                : description, 800));
        c.setCondition(sos.getUrgency());
        String area = sos.getApproxArea() != null ? sos.getApproxArea() : SosPrivacy.approximateArea(sos.getIncidentAddress());
        c.setAddress(clip(area, 250));
        c.setLatitude(RescueSupport.round2(sos.getLatitude()));
        c.setLongitude(RescueSupport.round2(sos.getLongitude()));
        c.setStatus(RescueStatus.OPEN);
        c = cases.saveAndFlush(c);
        addUpdate(c, user, "Case opened from an SOS request for " + sos.getPetName() + ".", RescueStatus.OPEN);
        User owner = sos.getOwner();
        Long cid = c.getId();
        String body = RescueSupport.firstName(user) + ", a Pettis volunteer, opened a rescue case for "
                + sos.getPetName() + ". Follow it under Rescue & Foster.";
        RescueSupport.notifySafely(() -> notifications.notify(owner, NotificationType.RESCUE_UPDATE,
                "A volunteer is looking at your SOS", body, "/rescue?case=" + cid));
        return detail(c, user, null, null);
    }

    /** A case for the pet the volunteer just scanned, claimed by that volunteer right away. */
    @Transactional
    public CaseView createFromScan(User user, Long accessId, QrCaseRequest req) {
        RescueSupport.requireVolunteer(user);
        RescueAccessLog access = accessLogs.findByIdAndVolunteer(accessId, user)
                .orElseThrow(() -> ApiException.notFound("Scan not found"));
        Map<String, String> problems = new LinkedHashMap<>();
        String description = req == null ? null : RescueSupport.trim(req.description());
        if (description != null && (description.length() < 10 || description.length() > 800)) {
            problems.put("description", "Description must be 10-800 characters");
        }
        SosUrgency condition = SosUrgency.MEDIUM;
        if (req != null && req.condition() != null && !req.condition().isBlank()) {
            condition = RescueSupport.parseEnum(SosUrgency.class, req.condition());
            if (condition == null) {
                problems.put("condition", "Condition must be CRITICAL, HIGH or MEDIUM");
            }
        }
        String address = req == null ? null : RescueSupport.trim(req.address());
        if (address != null && address.length() > 250) {
            problems.put("address", "Address must be at most 250 characters");
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Pet pet = pets.findById(access.getPetId()).orElseThrow(() -> ApiException.notFound("This pet no longer exists"));
        List<RescueCase> existing = cases.findActiveQrCases(pet.getId(), user, ACTIVE);
        if (!existing.isEmpty()) {
            return detail(existing.get(0), user, null, null);
        }
        long active = cases.countByClaimedByAndStatusIn(user, ACTIVE);
        if (active >= MAX_ACTIVE_CASES) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_ACTIVE_CASES
                    + " active cases. Resolve or release one first.");
        }
        limiter.check(Action.RESCUE_CASE, user.getId());
        VolunteerProfile profile = volunteers.findByUserId(user.getId()).orElse(null);
        if (address == null) {
            if (access.getLatitude() != null) {
                address = "Near " + RescueSupport.round2(access.getLatitude()) + ", "
                        + RescueSupport.round2(access.getLongitude());
            } else if (profile != null) {
                address = profile.getArea() == null ? profile.getCity() : profile.getArea() + ", " + profile.getCity();
            } else {
                address = "Location not shared";
            }
        }
        RescueCase c = new RescueCase();
        c.setReporter(user);
        c.setSource(RescueSource.QR_SCAN);
        c.setPetId(pet.getId());
        c.setSpecies(clip(pet.getSpecies(), 40));
        c.setDescription(description != null ? description
                : clip("Found " + pet.getName() + " wearing a Pettis tag (" + pet.getTagCode() + ").", 800));
        c.setCondition(condition);
        c.setAddress(address);
        c.setLatitude(access.getLatitude());
        c.setLongitude(access.getLongitude());
        c.setStatus(RescueStatus.CLAIMED);
        c.setClaimedBy(user);
        c.setClaimedAt(Instant.now());
        c = cases.saveAndFlush(c);
        addUpdate(c, user, "Case opened after scanning " + pet.getName() + "'s tag. "
                + RescueSupport.firstName(user) + " is taking care of it.", RescueStatus.CLAIMED);
        if (profile != null && active + 1 >= MAX_ACTIVE_CASES && profile.getStatus() == VolunteerStatus.AVAILABLE) {
            profile.setStatus(VolunteerStatus.BUSY);
            volunteers.save(profile);
        }
        User owner = pet.getOwner();
        Long cid = c.getId();
        String body = RescueSupport.firstName(user) + ", a Pettis volunteer, found " + pet.getName()
                + " and opened a rescue case near " + address + ".";
        RescueSupport.notifySafely(() -> notifications.notify(owner, NotificationType.RESCUE_UPDATE,
                "A volunteer is helping " + pet.getName(), body, "/rescue?case=" + cid));
        return detail(c, user, null, null);
    }

    // ---------- stray reports and stakeholders ----------

    @Transactional
    public CaseView reportStray(User user, String species, String description, String condition, String address,
                                Double lat, Double lng, MultipartFile photo) {
        Map<String, String> problems = new LinkedHashMap<>();
        String sp = RescueSupport.trim(species);
        if (sp == null) {
            problems.put("species", "Species is required");
        } else if (sp.length() > 40) {
            problems.put("species", "Species must be at most 40 characters");
        }
        String desc = RescueSupport.trim(description);
        if (desc == null || desc.length() < 10) {
            problems.put("description", "Describe the animal and its situation (at least 10 characters)");
        } else if (desc.length() > 800) {
            problems.put("description", "Description must be at most 800 characters");
        }
        SosUrgency cond = RescueSupport.parseEnum(SosUrgency.class, condition);
        if (cond == null) {
            problems.put("condition", "Choose the animal's condition");
        }
        String addr = RescueSupport.trim(address);
        if (addr == null) {
            problems.put("address", "Address or landmark is required");
        } else if (addr.length() > 250) {
            problems.put("address", "Address must be at most 250 characters");
        }
        RescueSupport.checkCoordinates(lat, lng, "latitude", "longitude", problems);
        boolean hasPhoto = photo != null && !photo.isEmpty();
        if (hasPhoto) {
            String type = photo.getContentType() == null ? "" : photo.getContentType().toLowerCase(Locale.ROOT);
            if (!PHOTO_TYPES.contains(type)) {
                problems.put("photo", PhotoStorageService.WRONG_TYPE);
            } else if (photo.getSize() > MAX_PHOTO_BYTES) {
                problems.put("photo", "Photo must be at most 5 MB");
            }
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        limiter.check(Action.STRAY_REPORT, user.getId());
        String photoUrl = hasPhoto ? photos.store(photo) : null;
        RescueCase c = new RescueCase();
        c.setReporter(user);
        c.setSource(RescueSource.STRAY_REPORT);
        c.setSpecies(sp);
        c.setDescription(desc);
        c.setCondition(cond);
        c.setPhotoUrl(photoUrl);
        c.setAddress(addr);
        c.setLatitude(lat);
        c.setLongitude(lng);
        c.setStatus(RescueStatus.OPEN);
        c = cases.saveAndFlush(c);
        addUpdate(c, user, "Stray reported by " + RescueSupport.firstName(user) + ".", RescueStatus.OPEN);
        RescueCase saved = c;
        RescueSupport.notifySafely(() -> notifyNearbyVolunteers(saved));
        return detail(c, user, null, null);
    }

    /** Cases I reported, or that concern my SOS requests or my pets, newest activity first, with timelines. */
    @Transactional(readOnly = true)
    public Paged<CaseView> mine(User user, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        List<Long> sosIds = sosRequests.findByOwnerOrderByCreatedAtDesc(user).stream().map(SosRequest::getId).toList();
        List<Long> petIds = pets.findByOwnerOrderByCreatedAtDesc(user).stream().map(Pet::getId).toList();
        Page<RescueCase> found = cases.findForStakeholder(user, sosIds.isEmpty() ? RescueSupport.NO_IDS : sosIds,
                petIds.isEmpty() ? RescueSupport.NO_IDS : petIds, pr);
        Map<Long, List<UpdateView>> timelines = timelines(found.getContent());
        Map<Long, String> petNames = petNames(found.getContent());
        List<CaseView> items = found.getContent().stream()
                .map(c -> toView(c, user, timelines.getOrDefault(c.getId(), List.of()), petNames, null, null,
                        c.getClaimedBy() != null))
                .toList();
        return new Paged<>(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    // ===== IMPORTANT: access check, returns 404 unless the person is part of the case =====
    /** Reporter, SOS owner, pet owner or the claimed volunteer only; a 404 for everyone else. */
    @Transactional(readOnly = true)
    public CaseView getForStakeholder(User user, Long id) {
        RescueCase c = load(id);
        boolean allowed = RescueSupport.same(c.getClaimedBy(), user)
                || stakeholders(c).stream().anyMatch(u -> RescueSupport.same(u, user));
        if (!allowed) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return detail(c, user, null, null);
    }

    /** Own rescue case check for foster requests. */
    @Transactional(readOnly = true)
    public boolean isReporter(User user, Long caseId) {
        return cases.findDetail(caseId).map(c -> RescueSupport.same(c.getReporter(), user)).orElse(false);
    }

    // ---------- helpers ----------

    private RescueCase load(Long id) {
        return cases.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    private VolunteerProfile requireProfile(User user) {
        return volunteers.findByUserId(user.getId())
                .orElseThrow(() -> ApiException.badRequest("Set up your volunteer profile first"));
    }

    private RescueCase saveOrConflict(RescueCase c, String message) {
        try {
            return cases.saveAndFlush(c);
        } catch (OptimisticLockingFailureException | OptimisticLockException e) {
            throw new ApiException(HttpStatus.CONFLICT, message);
        }
    }

    private void addUpdate(RescueCase c, User author, String text, RescueStatus after) {
        RescueUpdate u = new RescueUpdate();
        u.setRescueCase(c);
        u.setAuthor(author);
        u.setText(clip(text, 400));
        u.setStatusAfter(after);
        updates.save(u);
    }

    /** BUSY goes back to AVAILABLE once the volunteer is under the active-case limit. */
    private void freeStatus(User user, VolunteerProfile p) {
        if (p.getStatus() == VolunteerStatus.BUSY && cases.countByClaimedByAndStatusIn(user, ACTIVE) < MAX_ACTIVE_CASES) {
            p.setStatus(VolunteerStatus.AVAILABLE);
        }
    }

    /** Reporter, SOS owner and pet owner (each once). */
    private List<User> stakeholders(RescueCase c) {
        Map<Long, User> out = new LinkedHashMap<>();
        out.put(c.getReporter().getId(), c.getReporter());
        if (c.getSosRequestId() != null) {
            sosRequests.findById(c.getSosRequestId()).map(SosRequest::getOwner)
                    .ifPresent(u -> out.putIfAbsent(u.getId(), u));
        }
        if (c.getPetId() != null) {
            pets.findById(c.getPetId()).map(Pet::getOwner).ifPresent(u -> out.putIfAbsent(u.getId(), u));
        }
        return new ArrayList<>(out.values());
    }

    private void notifyStakeholders(RescueCase c, User actor, String title, String body) {
        Long cid = c.getId();
        List<User> people;
        try {
            people = stakeholders(c);
        } catch (RuntimeException e) {
            return;
        }
        for (User u : people) {
            if (!RescueSupport.same(u, actor)) {
                RescueSupport.notifySafely(() -> notifications.notify(u, NotificationType.RESCUE_UPDATE, title, body,
                        "/rescue?case=" + cid));
            }
        }
    }

    /** AVAILABLE volunteers whose city is in the address or whose radius contains the case, nearest first. */
    private void notifyNearbyVolunteers(RescueCase c) {
        String address = c.getAddress().toLowerCase(Locale.ROOT);
        List<VolunteerProfile> candidates = new ArrayList<>(volunteers.findByStatusExcept(VolunteerStatus.AVAILABLE,
                c.getReporter().getId(), PageRequest.of(0, 1000)));
        candidates.removeIf(v -> {
            boolean cityMatch = v.getCity() != null && address.contains(v.getCity().toLowerCase(Locale.ROOT));
            Double d = RescueSupport.distanceKm(c.getLatitude(), c.getLongitude(), v.getLatitude(), v.getLongitude());
            return !cityMatch && (d == null || d > v.getRadiusKm());
        });
        candidates.sort(Comparator.comparing((VolunteerProfile v) -> RescueSupport.distanceKm(c.getLatitude(),
                c.getLongitude(), v.getLatitude(), v.getLongitude()), Comparator.nullsLast(Comparator.<Double>naturalOrder())));
        String title = "A stray " + c.getSpecies().toLowerCase(Locale.ROOT) + " needs help";
        String body = c.getCondition().name().toLowerCase(Locale.ROOT) + " condition near " + c.getAddress() + ": "
                + c.getDescription();
        Long cid = c.getId();
        candidates.stream().limit(MAX_NOTIFIED).map(VolunteerProfile::getUser).forEach(u ->
                RescueSupport.notifySafely(() -> notifications.notify(u, NotificationType.RESCUE_UPDATE, title, body,
                        "/volunteer/cases/" + cid)));
    }

    private CaseView detail(RescueCase c, User viewer, Double originLat, Double originLng) {
        Map<Long, List<UpdateView>> timelines = timelines(List.of(c));
        boolean stakeholder = !RescueSupport.same(c.getClaimedBy(), viewer)
                && stakeholders(c).stream().anyMatch(u -> RescueSupport.same(u, viewer));
        return toView(c, viewer, timelines.getOrDefault(c.getId(), List.of()), petNames(List.of(c)), originLat,
                originLng, stakeholder && c.getClaimedBy() != null);
    }

    private Map<Long, List<UpdateView>> timelines(Collection<RescueCase> list) {
        if (list.isEmpty()) {
            return Map.of();
        }
        return updates.findForCases(list.stream().map(RescueCase::getId).toList()).stream()
                .collect(Collectors.groupingBy(u -> u.getRescueCase().getId(), LinkedHashMap::new,
                        Collectors.mapping(u -> new UpdateView(u.getId(), RescueSupport.firstName(u.getAuthor()),
                                u.getText(), u.getStatusAfter(), u.getCreatedAt()), Collectors.toList())));
    }

    private Map<Long, String> petNames(Collection<RescueCase> list) {
        List<Long> ids = list.stream().map(RescueCase::getPetId).filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return pets.findAllById(ids).stream().collect(Collectors.toMap(Pet::getId, Pet::getName, (a, b) -> a));
    }

    /** showVolunteerPhone: the viewer is a stakeholder of a claimed case. */
    private CaseView toView(RescueCase c, User viewer, List<UpdateView> timeline, Map<Long, String> petNames,
                            Double originLat, Double originLng, boolean showVolunteerPhone) {
        String phone = null;
        if (showVolunteerPhone && c.getClaimedBy() != null) {
            User v = c.getClaimedBy();
            phone = volunteers.findByUserId(v.getId()).map(VolunteerProfile::getPhone).filter(p -> !p.isBlank())
                    .orElse(v.getPhone());
        }
        return new CaseView(c.getId(), c.getSource(), c.getSosRequestId(), c.getPetId(),
                c.getPetId() == null ? null : petNames.get(c.getPetId()), c.getSpecies(), c.getDescription(),
                c.getCondition(), UploadUrls.current(c.getPhotoUrl()), c.getAddress(), c.getLatitude(),
                c.getLongitude(), RescueSupport.distanceKm(originLat, originLng, c.getLatitude(), c.getLongitude()),
                c.getStatus(), c.getClaimedBy() == null ? null : RescueSupport.firstName(c.getClaimedBy()),
                RescueSupport.same(c.getClaimedBy(), viewer), phone, c.getClaimedAt(), c.getResolution(),
                RescueSupport.firstName(c.getReporter()), RescueSupport.same(c.getReporter(), viewer), timeline,
                c.getCreatedAt(), c.getUpdatedAt());
    }

    static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
