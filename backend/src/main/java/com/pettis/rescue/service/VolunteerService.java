// Volunteer profiles, availability and numbers.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.RescueRateLimiter;
import com.pettis.common.ratelimit.RescueRateLimiter.Action;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.repository.HealthRecordRepository;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.dto.AlertDtos.LocationRequest;
import com.pettis.petid.dto.PetDtos.PublicPetResponse;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.service.ScanService;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.model.FosterOfferStatus;
import com.pettis.rescue.model.RescueAccessLog;
import com.pettis.rescue.model.RescueCase;
import com.pettis.rescue.model.RescueStatus;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerSkill;
import com.pettis.rescue.model.VolunteerStatus;
import com.pettis.rescue.repository.FosterOfferRepository;
import com.pettis.rescue.repository.PetRescueConsentRepository;
import com.pettis.rescue.repository.RescueAccessLogRepository;
import com.pettis.rescue.repository.RescueCaseRepository;
import com.pettis.rescue.repository.VolunteerProfileRepository;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.repository.SosRequestRepository;
import com.pettis.sos.service.SosBoardService;
import com.pettis.sos.service.SosPrivacy;
import com.pettis.vaccinations.model.Vaccination;
import com.pettis.vaccinations.repository.VaccinationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Volunteer side (Module 3, Pronoy): the profile, availability status and stats; a read-only view of OPEN SOS
 * requests (every row passes through SosPrivacy: approximate area, rounded coordinates, first name, never the
 * address or phone); and QR tag scans by rescuers.
 * <p>
 * A scan uses ScanService exactly like the public scan page does (recordScan, and attachLocation when coordinates
 * are given), so the owner gets the normal scan alert. The rescue view adds a medical summary only when the owner
 * turned on PetRescueConsent.shareMedicalWithVolunteers for that pet. Every scan is logged and the owner is notified.
 */
@Service
public class VolunteerService {

    public static final int MAX_SCAN_TAG_LENGTH = 200;

    private final VolunteerProfileRepository volunteers;
    private final RescueCaseRepository cases;
    private final RescueAccessLogRepository accessLogs;
    private final FosterOfferRepository fosterOffers;
    private final SosRequestRepository sosRequests;
    private final PetRepository pets;
    private final ScanService scans;
    private final HealthRecordRepository healthRecords;
    private final VaccinationRepository vaccinations;
    private final PetRescueConsentRepository consents;
    private final NotificationCenter notifications;
    private final RescueRateLimiter limiter;
    private final AppProperties props;

    public VolunteerService(VolunteerProfileRepository volunteers, RescueCaseRepository cases,
                            RescueAccessLogRepository accessLogs, FosterOfferRepository fosterOffers,
                            SosRequestRepository sosRequests, PetRepository pets, ScanService scans,
                            HealthRecordRepository healthRecords, VaccinationRepository vaccinations,
                            PetRescueConsentRepository consents, NotificationCenter notifications,
                            RescueRateLimiter limiter, AppProperties props) {
        this.volunteers = volunteers;
        this.cases = cases;
        this.accessLogs = accessLogs;
        this.fosterOffers = fosterOffers;
        this.sosRequests = sosRequests;
        this.pets = pets;
        this.scans = scans;
        this.healthRecords = healthRecords;
        this.vaccinations = vaccinations;
        this.consents = consents;
        this.notifications = notifications;
        this.limiter = limiter;
        this.props = props;
    }

    // ---------- profile ----------

    @Transactional(readOnly = true)
    public VolunteerProfileView profile(User user) {
        RescueSupport.requireVolunteer(user);
        return toView(volunteers.findByUserId(user.getId())
                .orElseThrow(() -> ApiException.notFound("Volunteer profile not found")));
    }

    /** Creates the profile when it is missing. */
    @Transactional
    public VolunteerProfileView updateProfile(User user, VolunteerProfileForm req) {
        RescueSupport.requireVolunteer(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String city = RescueSupport.trim(req.city());
        if (city == null) {
            problems.put("city", "City is required");
        } else if (city.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String area = RescueSupport.trim(req.area());
        if (area != null && area.length() > 80) {
            problems.put("area", "Area must be at most 80 characters");
        }
        RescueSupport.checkCoordinates(req.latitude(), req.longitude(), "latitude", "longitude", problems);
        int radius = req.radiusKm() == null ? VolunteerProfile.DEFAULT_RADIUS_KM : req.radiusKm();
        if (radius < 1 || radius > 100) {
            problems.put("radiusKm", "Radius must be between 1 and 100 km");
        }
        Set<VolunteerSkill> skills = parseSkills(req.skills(), problems);
        int capacity = req.fosterCapacity() == null ? 0 : req.fosterCapacity();
        if (capacity < 0 || capacity > 5) {
            problems.put("fosterCapacity", "Foster capacity must be between 0 and 5");
        }
        String bio = RescueSupport.trim(req.bio());
        if (bio != null && bio.length() > 500) {
            problems.put("bio", "Bio must be at most 500 characters");
        }
        String phone = RescueSupport.trim(req.phone());
        if (phone != null && phone.length() > 30) {
            problems.put("phone", "Phone must be at most 30 characters");
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        VolunteerProfile p = volunteers.findByUserId(user.getId()).orElseGet(() -> {
            VolunteerProfile created = new VolunteerProfile();
            created.setUser(user);
            return created;
        });
        p.setCity(city);
        p.setArea(area);
        p.setLatitude(req.latitude());
        p.setLongitude(req.longitude());
        p.setRadiusKm(radius);
        p.getSkills().clear();
        p.getSkills().addAll(skills);
        p.setHasVehicle(Boolean.TRUE.equals(req.hasVehicle()));
        p.setCanFoster(Boolean.TRUE.equals(req.canFoster()));
        p.setFosterCapacity(Boolean.TRUE.equals(req.canFoster()) ? capacity : 0);
        p.setBio(bio);
        p.setPhone(phone);
        return toView(volunteers.saveAndFlush(p));
    }

    @Transactional
    public VolunteerProfileView setStatus(User user, StatusRequest req) {
        RescueSupport.requireVolunteer(user);
        VolunteerStatus status = req == null ? null : RescueSupport.parseEnum(VolunteerStatus.class, req.status());
        if (status == null) {
            throw new RescueFieldException("status", "Status must be AVAILABLE, BUSY or OFFLINE");
        }
        VolunteerProfile p = volunteers.findByUserId(user.getId())
                .orElseThrow(() -> ApiException.notFound("Volunteer profile not found"));
        p.setStatus(status);
        return toView(volunteers.saveAndFlush(p));
    }

    @Transactional(readOnly = true)
    public VolunteerStats stats(User user) {
        RescueSupport.requireVolunteer(user);
        VolunteerProfile p = volunteers.findByUserId(user.getId()).orElse(null);
        return new VolunteerStats(p == null ? VolunteerStatus.OFFLINE : p.getStatus(),
                p == null ? 0 : p.getRescuesCompleted(), p == null ? 0 : p.getFostersCompleted(),
                cases.countByClaimedByAndStatusIn(user, RescueCaseService.ACTIVE), RescueCaseService.MAX_ACTIVE_CASES,
                cases.countByStatus(RescueStatus.OPEN), accessLogs.countByVolunteer(user),
                fosterOffers.countByVolunteerAndStatus(user, FosterOfferStatus.OFFERED));
    }

    /** Registration and profile updates: at least one skill, every value a known VolunteerSkill. */
    public static Set<VolunteerSkill> parseSkills(List<String> raw, Map<String, String> problems) {
        Set<VolunteerSkill> skills = EnumSet.noneOf(VolunteerSkill.class);
        if (raw == null || raw.stream().allMatch(s -> s == null || s.isBlank())) {
            problems.put("skills", "Choose at least one skill");
            return skills;
        }
        for (String s : raw) {
            if (s == null || s.isBlank()) {
                continue;
            }
            VolunteerSkill skill = RescueSupport.parseEnum(VolunteerSkill.class, s);
            if (skill == null) {
                problems.put("skills", "Unknown skill: " + s.trim());
                return skills;
            }
            skills.add(skill);
        }
        return skills;
    }

    // ---------- SOS board (read-only) ----------

    @Transactional(readOnly = true)
    public Paged<SosBoardItem> sosBoard(User user, Double lat, Double lng, Integer page, Integer size) {
        RescueSupport.requireVolunteer(user);
        Map<String, String> problems = new LinkedHashMap<>();
        RescueSupport.checkCoordinates(lat, lng, "lat", "lng", problems);
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Page<SosRequest> found = sosRequests.findBoard(user, EnumSet.of(SosStatus.OPEN),
                EnumSet.allOf(SosAssistanceType.class), EnumSet.allOf(SosUrgency.class),
                Instant.now().minus(SosBoardService.OPEN_ON_BOARD_FOR), "%", pr);
        List<Long> ids = found.getContent().stream().map(SosRequest::getId).toList();
        Map<Long, Long> caseBySos = ids.isEmpty() ? Map.of()
                : cases.findForSos(ids, RescueCaseService.NOT_DONE).stream()
                        .collect(Collectors.toMap(RescueCase::getSosRequestId, RescueCase::getId, (a, b) -> a));
        Double oLat = lat;
        Double oLng = lng;
        if (oLat == null) {
            VolunteerProfile p = volunteers.findByUserId(user.getId()).orElse(null);
            if (p != null) {
                oLat = p.getLatitude();
                oLng = p.getLongitude();
            }
        }
        Double originLat = oLat;
        Double originLng = oLng;
        List<SosBoardItem> items = found.getContent().stream().map(s -> {
            Double rLat = SosPrivacy.roundCoordinate(s.getLatitude());
            Double rLng = SosPrivacy.roundCoordinate(s.getLongitude());
            String area = s.getApproxArea() != null ? s.getApproxArea() : SosPrivacy.approximateArea(s.getIncidentAddress());
            return new SosBoardItem(s.getId(), s.getPetName(), s.getSpecies(), s.getBreed(),
                    s.getAssistanceType().name(), s.getUrgency(), RescueCaseService.clip(s.getDescription(), 300), area,
                    rLat, rLng, RescueSupport.distanceKm(originLat, originLng, rLat, rLng),
                    SosPrivacy.firstName(s.getOwner(), "Owner"), s.getCreatedAt(), caseBySos.get(s.getId()));
        }).toList();
        return new Paged<>(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    // ---------- QR scan ----------

    @Transactional
    public RescueView scan(User user, ScanRequest req, String userAgent) {
        RescueSupport.requireVolunteer(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String code = tagCodeOf(req.tagCode());
        if (code == null) {
            problems.put("tagCode", "Enter a tag code or paste the QR link");
        } else if (code.length() > 20) {
            problems.put("tagCode", "This does not look like a Pettis tag code");
        }
        RescueSupport.checkCoordinates(req.latitude(), req.longitude(), "latitude", "longitude", problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        // Same lookup as ScanService (its repository method); unknown tags are a 404
        Pet pet = pets.findByTagCodeWithOwner(code)
                .orElseThrow(() -> ApiException.notFound("This pet tag was not found"));
        limiter.check(Action.VOLUNTEER_SCAN, user.getId());

        PublicPetResponse info = scans.publicInfo(code);
        String agent = "Pettis volunteer scan" + (userAgent == null ? "" : " - " + userAgent);
        scans.recordScan(code, agent);
        if (req.latitude() != null) {
            scans.attachLocation(code, new LocationRequest(req.latitude(), req.longitude()));
        }
        boolean share = consents.findByPetId(pet.getId()).map(c -> c.isShareMedicalWithVolunteers()).orElse(false);
        MedicalSummary medical = share ? medicalSummary(pet) : null;

        RescueAccessLog log = new RescueAccessLog();
        log.setVolunteer(user);
        log.setPetId(pet.getId());
        log.setTagCode(pet.getTagCode());
        log.setLatitude(req.latitude());
        log.setLongitude(req.longitude());
        log.setMedicalShown(share);
        log = accessLogs.saveAndFlush(log);

        String near;
        if (req.latitude() != null) {
            near = RescueSupport.round2(req.latitude()) + ", " + RescueSupport.round2(req.longitude());
        } else {
            near = volunteers.findByUserId(user.getId())
                    .map(p -> p.getArea() == null ? p.getCity() : p.getArea() + ", " + p.getCity())
                    .orElse("an unknown place");
        }
        User owner = pet.getOwner();
        String body = "A volunteer scanned " + pet.getName() + "'s tag near " + near + "."
                + (share ? " Your medical summary was shared with them." : " No medical details were shared.")
                + (req.latitude() != null ? " Map: " + RescueSupport.mapLink(req.latitude(), req.longitude()) : "");
        String link = "/rescue?tab=privacy";
        RescueSupport.notifySafely(() -> notifications.notify(owner, NotificationType.PET_SCAN_ACCESS,
                "A volunteer scanned " + pet.getName() + "'s tag", body, link));

        return new RescueView(log.getId(), info.name(), info.species(), info.breed(), info.ageYears(),
                info.photoUrl(), info.tagCode(), info.ownerName(), info.ownerPhone(), info.careNotes(), share, medical,
                log.getCreatedAt());
    }

    @Transactional
    public NotifyResult notifyOwner(User user, Long accessId, NotifyOwnerRequest req) {
        RescueSupport.requireVolunteer(user);
        RescueAccessLog access = accessLogs.findByIdAndVolunteer(accessId, user)
                .orElseThrow(() -> ApiException.notFound("Scan not found"));
        Map<String, String> problems = new LinkedHashMap<>();
        String message = req == null ? null : RescueSupport.trim(req.message());
        if (message == null) {
            problems.put("message", "Write a short message for the owner");
        } else if (message.length() > 300) {
            problems.put("message", "Message must be at most 300 characters");
        }
        Double lat = req == null ? null : req.latitude();
        Double lng = req == null ? null : req.longitude();
        RescueSupport.checkCoordinates(lat, lng, "latitude", "longitude", problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Pet pet = pets.findById(access.getPetId()).orElseThrow(() -> ApiException.notFound("This pet no longer exists"));
        limiter.check(Action.NOTIFY_OWNER, user.getId());
        if (lat == null) {
            lat = access.getLatitude();
            lng = access.getLongitude();
        }
        String map = lat == null ? null : RescueSupport.mapLink(lat, lng);
        String body = RescueCaseService.clip(message, 220) + (map == null ? "" : " · Map: " + map);
        String link = "/rescue?tab=privacy";
        try {
            notifications.notify(pet.getOwner(), NotificationType.RESCUE_UPDATE,
                    RescueSupport.firstName(user) + " (volunteer) about " + pet.getName(), body, link);
            return new NotifyResult(true, "The owner has been notified.");
        } catch (Exception e) {
            return new NotifyResult(false, "Could not notify the owner right now. Please try again.");
        }
    }

    // ---------- helpers ----------

    /** A tag code, or the last path segment of a pasted QR link ("https://.../pet/PET-7K2MNG?x=1" -> "PET-7K2MNG"). */
    public static String tagCodeOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        if (s.length() > MAX_SCAN_TAG_LENGTH) {
            s = s.substring(0, MAX_SCAN_TAG_LENGTH);
        }
        int cut = s.indexOf('?');
        if (cut >= 0) {
            s = s.substring(0, cut);
        }
        cut = s.indexOf('#');
        if (cut >= 0) {
            s = s.substring(0, cut);
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        int slash = s.lastIndexOf('/');
        if (slash >= 0) {
            s = s.substring(slash + 1);
        }
        s = s.trim().toUpperCase(Locale.ROOT);
        return s.isEmpty() ? null : s;
    }

    /** Allergies, the last 5 records and vaccination status, read through the existing repositories. */
    private MedicalSummary medicalSummary(Pet pet) {
        User owner = pet.getOwner();
        List<AllergyItem> allergies = healthRecords.findForOwnerAndPetAndType(owner, pet.getId(), RecordType.ALLERGY)
                .stream().map(r -> new AllergyItem(r.getTitle(), r.getSeverity())).toList();
        List<HealthRecord> all = healthRecords.findForOwnerAndPet(owner, pet.getId());
        List<RecordItem> recent = all.stream().limit(5)
                .map(r -> new RecordItem(r.getTitle(), r.getType(), r.getRecordDate())).toList();
        LocalDate today = LocalDate.now(ZoneId.of(props.timezone()));
        List<VaccineItem> vax = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Vaccination v : vaccinations.findForOwnerAndPet(owner, pet.getId())) {
            if (seen.add(v.getVaccineName().trim().toLowerCase(Locale.ROOT))) {
                boolean overdue = v.getNextDueOn() != null && v.getNextDueOn().isBefore(today);
                vax.add(new VaccineItem(v.getVaccineName(), v.getVaccinatedOn(), v.getNextDueOn(), overdue));
            }
        }
        String status = vax.isEmpty() ? "NO_RECORDS"
                : vax.stream().anyMatch(VaccineItem::overdue) ? "OVERDUE" : "UP_TO_DATE";
        return new MedicalSummary(allergies, recent, vax, status);
    }

    static VolunteerProfileView toView(VolunteerProfile p) {
        List<VolunteerSkill> skills = p.getSkills().stream().sorted().toList();
        return new VolunteerProfileView(p.getId(), p.getUser().getFullName(), p.getCity(), p.getArea(),
                p.getLatitude(), p.getLongitude(), p.getRadiusKm(), skills, p.isHasVehicle(), p.isCanFoster(),
                p.getFosterCapacity(), p.getBio(), p.getPhone(), p.getStatus(), p.getRescuesCompleted(),
                p.getFostersCompleted(), p.getCreatedAt());
    }
}
