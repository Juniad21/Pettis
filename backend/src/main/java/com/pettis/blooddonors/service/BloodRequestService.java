// Blood requests, donor answers and invitations.
// Feature: Blood Donors.
package com.pettis.blooddonors.service;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.dto.BloodDtos.*;
import com.pettis.blooddonors.model.BloodDonorProfile;
import com.pettis.blooddonors.model.BloodRequest;
import com.pettis.blooddonors.model.BloodRequestStatus;
import com.pettis.blooddonors.model.BloodResponse;
import com.pettis.blooddonors.model.BloodResponseStatus;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.model.BloodUrgency;
import com.pettis.blooddonors.repository.BloodDonorProfileRepository;
import com.pettis.blooddonors.repository.BloodRequestRepository;
import com.pettis.blooddonors.repository.BloodResponseRepository;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.RescueRateLimiter;
import com.pettis.common.ratelimit.RescueRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.service.RescueSupport;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blood requests, the open-request board, donor responses and invitations (Module 3, Pronoy).
 * <ul>
 *   <li>Any logged-in user (volunteers included) can read the board and the basic fields of a request; the
 *       requester's contactPhone is shown only to the requester and to donors whose response was accepted.</li>
 *   <li>At most {@value #MAX_OPEN} OPEN requests per user. A new request notifies up to {@value #MAX_NOTIFIED}
 *       owners of the nearest compatible, eligible donors (never the requester).</li>
 *   <li>One response per donor and request (unique constraint; a repeat is a 409). An invitation from the requester
 *       is a response with invited=true that the donor confirms by responding.</li>
 *   <li>Notifications go through NotificationCenter inside try/catch. Rate limits are checked last.</li>
 * </ul>
 */
@Service
public class BloodRequestService {

    private static final Logger log = LoggerFactory.getLogger(BloodRequestService.class);

    public static final int MAX_OPEN = 3;
    public static final int MAX_NOTIFIED = 30;
    static final Duration MAX_AHEAD = Duration.ofDays(30);
    static final String NOT_FOUND = "Blood request not found";
    static final String RESPONSE_NOT_FOUND = "Response not found";
    private static final Set<BloodResponseStatus> ACTIVE =
            EnumSet.of(BloodResponseStatus.OFFERED, BloodResponseStatus.ACCEPTED);

    private final BloodRequestRepository requests;
    private final BloodResponseRepository responses;
    private final BloodDonorProfileRepository donors;
    private final PetRepository pets;
    private final NotificationCenter notifications;
    private final RescueRateLimiter limiter;
    private final AppProperties props;
    private final DateTimeFormatter when;

    public BloodRequestService(BloodRequestRepository requests, BloodResponseRepository responses,
                               BloodDonorProfileRepository donors, PetRepository pets,
                               NotificationCenter notifications, RescueRateLimiter limiter, AppProperties props) {
        this.requests = requests;
        this.responses = responses;
        this.donors = donors;
        this.pets = pets;
        this.notifications = notifications;
        this.limiter = limiter;
        this.props = props;
        this.when = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH).withZone(ZoneId.of(props.timezone()));
    }

    private LocalDate today() {
        return LocalDate.now(ZoneId.of(props.timezone()));
    }

    // ---------- requests ----------

    @Transactional
    public RequestView create(User user, BloodRequestForm req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        BloodSpecies species = RescueSupport.parseEnum(BloodSpecies.class, req.species());
        if (species == null) {
            problems.put("species", "Choose dog or cat");
        }
        String needed = null;
        if (req.bloodTypeNeeded() == null || req.bloodTypeNeeded().isBlank()) {
            problems.put("bloodTypeNeeded", "Choose the blood type needed (or Any)");
        } else if (species != null) {
            needed = BloodRules.normalizeNeededType(species, req.bloodTypeNeeded());
            if (needed == null) {
                problems.put("bloodTypeNeeded", "This blood type does not exist for " + species.name().toLowerCase());
            }
        }
        BloodUrgency urgency = RescueSupport.parseEnum(BloodUrgency.class, req.urgency());
        if (urgency == null) {
            problems.put("urgency", "Choose routine, urgent or critical");
        }
        String clinic = RescueSupport.trim(req.clinicName());
        if (clinic == null) {
            problems.put("clinicName", "Clinic name is required");
        } else if (clinic.length() > 120) {
            problems.put("clinicName", "Clinic name must be at most 120 characters");
        }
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
        RescueSupport.checkCoordinates(req.lat(), req.lng(), "lat", "lng", problems);
        Instant now = Instant.now();
        if (req.neededBy() == null) {
            problems.put("neededBy", "Say by when the blood is needed");
        } else if (!req.neededBy().isAfter(now)) {
            problems.put("neededBy", "The needed-by time must be in the future");
        } else if (req.neededBy().isAfter(now.plus(MAX_AHEAD))) {
            problems.put("neededBy", "The needed-by time must be within 30 days");
        }
        int units = req.unitsNeeded() == null ? 1 : req.unitsNeeded();
        if (units < 1 || units > 5) {
            problems.put("unitsNeeded", "Units needed must be between 1 and 5");
        }
        String phone = RescueSupport.trim(req.contactPhone());
        if (phone == null) {
            problems.put("contactPhone", "Contact phone is required");
        } else if (phone.length() < 6 || phone.length() > 20) {
            problems.put("contactPhone", "Contact phone must be 6-20 characters");
        }
        String note = RescueSupport.trim(req.note());
        if (note != null && note.length() > 400) {
            problems.put("note", "Note must be at most 400 characters");
        }
        if (req.patientPetId() != null && pets.findByIdAndOwner(req.patientPetId(), user).isEmpty()) {
            problems.put("patientPetId", "Choose one of your pets");
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        if (requests.countByRequesterAndStatus(user, BloodRequestStatus.OPEN) >= MAX_OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_OPEN
                    + " open blood requests. Fulfil or cancel one first.");
        }
        limiter.check(Action.BLOOD_REQUEST, user.getId());

        BloodRequest r = new BloodRequest();
        r.setRequester(user);
        r.setPatientPetId(req.patientPetId());
        r.setSpecies(species);
        r.setBloodTypeNeeded(needed);
        r.setUrgency(urgency);
        r.setClinicName(clinic);
        r.setCity(city);
        r.setArea(area);
        r.setLatitude(req.lat());
        r.setLongitude(req.lng());
        r.setNeededBy(req.neededBy());
        r.setUnitsNeeded(units);
        r.setContactPhone(phone);
        r.setNote(note);
        r.setStatus(BloodRequestStatus.OPEN);
        r = requests.saveAndFlush(r);
        BloodRequest saved = r;
        RescueSupport.notifySafely(() -> notifyMatchingDonors(saved));
        return toRequestView(r, user, List.of(), List.of());
    }

    @Transactional(readOnly = true)
    public RequestPage mine(User user, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Page<BloodRequest> found = requests.findMine(user, pr);
        Map<Long, List<ResponseView>> byRequest = responsesFor(found.getContent());
        List<RequestView> items = found.getContent().stream()
                .map(r -> toRequestView(r, user, byRequest.getOrDefault(r.getId(), List.of()), List.of()))
                .toList();
        return new RequestPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    /** Requester: everything. A donor with a response: their responses (and the phone once accepted). Others: basics. */
    @Transactional(readOnly = true)
    public RequestView get(User user, Long id) {
        BloodRequest r = requests.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (RescueSupport.same(r.getRequester(), user)) {
            return toRequestView(r, user, responsesFor(List.of(r)).getOrDefault(r.getId(), List.of()), List.of());
        }
        List<ResponseView> mine = responses.findForDonorOwnerAndRequests(user, List.of(r.getId())).stream()
                .map(this::toResponseView).toList();
        return toRequestView(r, user, List.of(), mine);
    }

    @Transactional
    public RequestView fulfil(User user, Long id) {
        return close(user, id, BloodRequestStatus.FULFILLED, "fulfilled");
    }

    @Transactional
    public RequestView cancel(User user, Long id) {
        return close(user, id, BloodRequestStatus.CANCELLED, "cancelled");
    }

    private RequestView close(User user, Long id, BloodRequestStatus target, String verb) {
        BloodRequest r = requests.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!RescueSupport.same(r.getRequester(), user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the requester can mark a request as " + verb);
        }
        if (r.getStatus() != BloodRequestStatus.OPEN) {
            throw ApiException.badRequest("Only open requests can be marked as " + verb);
        }
        r.setStatus(target);
        r = requests.saveAndFlush(r);
        List<BloodResponse> all = responses.findForRequests(List.of(r.getId()));
        Set<Long> notified = new HashSet<>();
        String title = "Blood request " + verb;
        String body = RescueSupport.firstName(user) + " marked the blood request at " + r.getClinicName() + " as "
                + verb + ". Thank you for offering to help.";
        for (BloodResponse x : all) {
            User owner = x.getDonorProfile().getOwner();
            if (ACTIVE.contains(x.getStatus()) && notified.add(owner.getId())) {
                RescueSupport.notifySafely(() -> notifications.notify(owner, NotificationType.BLOOD_RESPONSE, title,
                        body, "/blood/donate"));
            }
        }
        return toRequestView(r, user, all.stream().map(this::toResponseView).toList(), List.of());
    }

    // ---------- board ----------

    @Transactional(readOnly = true)
    public RequestPage board(User user, String species, String city, String urgency, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        Set<BloodSpecies> speciesSet = EnumSet.allOf(BloodSpecies.class);
        if (species != null && !species.isBlank()) {
            BloodSpecies s = RescueSupport.parseEnum(BloodSpecies.class, species);
            if (s == null) {
                problems.put("species", "Species must be DOG or CAT");
            } else {
                speciesSet = EnumSet.of(s);
            }
        }
        Set<BloodUrgency> urgencies = EnumSet.allOf(BloodUrgency.class);
        if (urgency != null && !urgency.isBlank()) {
            BloodUrgency u = RescueSupport.parseEnum(BloodUrgency.class, urgency);
            if (u == null) {
                problems.put("urgency", "Urgency must be ROUTINE, URGENT or CRITICAL");
            } else {
                urgencies = EnumSet.of(u);
            }
        }
        if (city != null && city.trim().length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Page<BloodRequest> found = requests.findBoard(Instant.now(), speciesSet, urgencies, RescueSupport.like(city),
                pr);
        List<Long> ids = found.getContent().stream().map(BloodRequest::getId).toList();
        Map<Long, List<ResponseView>> mine = ids.isEmpty() ? Map.of()
                : responses.findForDonorOwnerAndRequests(user, ids).stream().map(this::toResponseView)
                        .collect(Collectors.groupingBy(ResponseView::requestId));
        Map<Long, List<ResponseView>> all = responsesFor(found.getContent());
        List<RequestView> items = found.getContent().stream().map(r -> {
            boolean requester = RescueSupport.same(r.getRequester(), user);
            List<ResponseView> rs = all.getOrDefault(r.getId(), List.of());
            RequestView v = toRequestView(r, user, requester ? rs : List.of(), mine.getOrDefault(r.getId(), List.of()));
            return requester ? v : withCount(v, (int) rs.stream().filter(x -> ACTIVE.contains(x.status())).count());
        }).toList();
        return new RequestPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    // ---------- responses ----------

    @Transactional
    public ResponseView respond(User user, Long requestId, RespondRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String message = RescueSupport.trim(req.message());
        if (message != null && message.length() > 200) {
            problems.put("message", "Message must be at most 200 characters");
        }
        BloodDonorProfile d = null;
        if (req.donorProfileId() == null) {
            problems.put("donorProfileId", "Choose one of your donor pets");
        } else {
            d = donors.findByIdAndOwner(req.donorProfileId(), user).orElse(null);
            if (d == null) {
                problems.put("donorProfileId", "Choose one of your donor pets");
            }
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        BloodRequest r = requests.findDetail(requestId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (RescueSupport.same(r.getRequester(), user)) {
            throw ApiException.badRequest("You cannot respond to your own request");
        }
        if (r.getStatus() != BloodRequestStatus.OPEN || !r.getNeededBy().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "This request is no longer open");
        }
        BloodRules.Compatibility c = BloodRules.compatibility(r.getSpecies(), r.getBloodTypeNeeded(), d.getSpecies(),
                d.getBloodType());
        if (!c.compatible()) {
            throw new RescueFieldException("donorProfileId",
                    d.getPet().getName() + "'s blood type is not compatible with this request");
        }
        LocalDate today = today();
        if (!d.isAvailable()) {
            throw new RescueFieldException("donorProfileId", "Turn on availability for " + d.getPet().getName() + " first");
        }
        EligibilityView e = BloodDonorService.eligibilityOf(d, today);
        if (!e.eligible()) {
            throw new RescueFieldException("donorProfileId", d.getPet().getName() + " cannot donate right now: "
                    + e.reasons().get(0));
        }
        BloodResponse existing = responses.findForRequestAndDonor(r.getId(), d.getId()).orElse(null);
        BloodResponse x;
        if (existing != null) {
            if (!(existing.isInvited() && !existing.isConfirmedByDonor()
                    && existing.getStatus() == BloodResponseStatus.OFFERED)) {
                throw new ApiException(HttpStatus.CONFLICT, d.getPet().getName() + " has already responded to this request");
            }
            limiter.check(Action.BLOOD_RESPONSE, user.getId());
            existing.setConfirmedByDonor(true);
            existing.setMessage(message);
            x = responses.saveAndFlush(existing);
        } else {
            limiter.check(Action.BLOOD_RESPONSE, user.getId());
            x = new BloodResponse();
            x.setRequest(r);
            x.setDonorProfile(d);
            x.setMessage(message);
            x.setStatus(BloodResponseStatus.OFFERED);
            x.setInvited(false);
            x.setConfirmedByDonor(true);
            try {
                x = responses.saveAndFlush(x);
            } catch (DataIntegrityViolationException ex) {
                throw new ApiException(HttpStatus.CONFLICT, d.getPet().getName() + " has already responded to this request");
            }
        }
        User requester = r.getRequester();
        String body = RescueSupport.firstName(user) + "'s " + d.getSpecies().name().toLowerCase() + " "
                + d.getPet().getName() + " (" + label(d.getBloodType()) + ") can donate"
                + (message == null ? "." : ": " + message);
        RescueSupport.notifySafely(() -> notifications.notify(requester, NotificationType.BLOOD_RESPONSE,
                "A donor offered blood", body, "/blood/requests"));
        return toResponseView(x);
    }

    @Transactional
    public ResponseView withdraw(User user, Long responseId) {
        BloodResponse x = responses.findDetail(responseId)
                .filter(r -> RescueSupport.same(r.getDonorProfile().getOwner(), user))
                .orElseThrow(() -> ApiException.notFound(RESPONSE_NOT_FOUND));
        if (!ACTIVE.contains(x.getStatus())) {
            throw ApiException.badRequest("Only offered or accepted responses can be withdrawn");
        }
        x.setStatus(BloodResponseStatus.WITHDRAWN);
        x = responses.saveAndFlush(x);
        User requester = x.getRequest().getRequester();
        String body = RescueSupport.firstName(user) + " withdrew " + x.getDonorProfile().getPet().getName()
                + " from your blood request at " + x.getRequest().getClinicName() + ".";
        RescueSupport.notifySafely(() -> notifications.notify(requester, NotificationType.BLOOD_RESPONSE,
                "A donor withdrew", body, "/blood/requests"));
        return toResponseView(x);
    }

    @Transactional
    public ResponseView accept(User user, Long responseId) {
        BloodResponse x = loadForRequester(user, responseId);
        if (x.getRequest().getStatus() != BloodRequestStatus.OPEN) {
            throw ApiException.badRequest("This request is no longer open");
        }
        if (x.getStatus() != BloodResponseStatus.OFFERED) {
            throw ApiException.badRequest("Only offered responses can be accepted");
        }
        if (!x.isConfirmedByDonor()) {
            throw ApiException.badRequest("Wait until the donor's owner confirms your invitation");
        }
        x.setStatus(BloodResponseStatus.ACCEPTED);
        x = responses.saveAndFlush(x);
        User donorOwner = x.getDonorProfile().getOwner();
        BloodRequest r = x.getRequest();
        String body = RescueSupport.firstName(user) + " accepted " + x.getDonorProfile().getPet().getName()
                + "'s offer for " + r.getClinicName() + ", " + r.getCity() + ". Open the request to see the contact phone.";
        Long rid = r.getId();
        RescueSupport.notifySafely(() -> notifications.notify(donorOwner, NotificationType.BLOOD_RESPONSE,
                "Your blood donation offer was accepted", body, "/blood/donate?request=" + rid));
        return toResponseView(x);
    }

    @Transactional
    public ResponseView decline(User user, Long responseId) {
        BloodResponse x = loadForRequester(user, responseId);
        if (x.getStatus() != BloodResponseStatus.OFFERED) {
            throw ApiException.badRequest("Only offered responses can be declined");
        }
        x.setStatus(BloodResponseStatus.DECLINED);
        x = responses.saveAndFlush(x);
        User donorOwner = x.getDonorProfile().getOwner();
        String body = "Thank you for offering " + x.getDonorProfile().getPet().getName() + ". The requester at "
                + x.getRequest().getClinicName() + " does not need this donation.";
        RescueSupport.notifySafely(() -> notifications.notify(donorOwner, NotificationType.BLOOD_RESPONSE,
                "Blood donation offer declined", body, "/blood/donate"));
        return toResponseView(x);
    }

    /** The requester invites a donor found in the search. Idempotent: an existing response is returned as is. */
    @Transactional
    public ResponseView invite(User user, Long donorId, InviteRequest req) {
        if (req == null || req.requestId() == null) {
            throw new RescueFieldException("requestId", "Choose one of your open requests");
        }
        BloodDonorProfile d = donors.findDetail(donorId).orElseThrow(() -> ApiException.notFound("Donor not found"));
        if (RescueSupport.same(d.getOwner(), user)) {
            throw ApiException.badRequest("This is your own pet");
        }
        BloodRequest r = requests.findByIdAndRequester(req.requestId(), user).orElse(null);
        if (r == null || r.getStatus() != BloodRequestStatus.OPEN || !r.getNeededBy().isAfter(Instant.now())) {
            throw new RescueFieldException("requestId", "Choose one of your open requests");
        }
        if (!BloodRules.compatibility(r.getSpecies(), r.getBloodTypeNeeded(), d.getSpecies(), d.getBloodType())
                .compatible()) {
            throw new RescueFieldException("requestId", "This donor's blood type is not compatible with that request");
        }
        if (!BloodDonorService.availableNow(d, today())) {
            throw ApiException.badRequest("This donor is not available right now");
        }
        BloodResponse existing = responses.findForRequestAndDonor(r.getId(), d.getId()).orElse(null);
        if (existing != null) {
            return toResponseView(existing);
        }
        limiter.check(Action.BLOOD_INVITE, user.getId());
        BloodResponse x = new BloodResponse();
        x.setRequest(r);
        x.setDonorProfile(d);
        x.setStatus(BloodResponseStatus.OFFERED);
        x.setInvited(true);
        x.setConfirmedByDonor(false);
        try {
            x = responses.saveAndFlush(x);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "This donor is already linked to that request");
        }
        User donorOwner = d.getOwner();
        String body = RescueSupport.firstName(user) + " asks whether " + d.getPet().getName() + " can donate blood for a "
                + r.getSpecies().name().toLowerCase() + " at " + r.getClinicName() + ", " + r.getCity() + " ("
                + r.getUrgency().name().toLowerCase() + ", needed by " + when.format(r.getNeededBy()) + ").";
        Long rid = r.getId();
        RescueSupport.notifySafely(() -> notifications.notify(donorOwner, NotificationType.BLOOD_REQUEST,
                "You're invited to donate blood", body, "/blood/donate?request=" + rid));
        return toResponseView(x);
    }

    /** Responses and invitations of my donor pets, each with its request (phone only once accepted). */
    @Transactional(readOnly = true)
    public List<MyResponseView> myResponses(User user) {
        return responses.findForDonorOwner(user).stream().map(x -> {
            ResponseView rv = toResponseView(x);
            return new MyResponseView(rv, toRequestView(x.getRequest(), user, List.of(), List.of(rv)));
        }).toList();
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: ownership check, only the person who asked may answer =====
    private BloodResponse loadForRequester(User user, Long responseId) {
        return responses.findDetail(responseId)
                .filter(x -> RescueSupport.same(x.getRequest().getRequester(), user))
                .orElseThrow(() -> ApiException.notFound(RESPONSE_NOT_FOUND));
    }

    /** Owners of the nearest compatible, eligible donors (one notification per owner, never the requester). */
    private void notifyMatchingDonors(BloodRequest r) {
        LocalDate today = today();
        List<String> types = BloodRules.compatibleDonorTypes(r.getSpecies(), r.getBloodTypeNeeded());
        List<BloodDonorProfile> candidates = new ArrayList<>(donors.findCandidates(r.getSpecies(), types,
                r.getRequester().getId(), PageRequest.of(0, BloodDonorService.SEARCH_CANDIDATES)));
        candidates.removeIf(d -> !BloodDonorService.availableNow(d, today)
                || !BloodDonorService.eligibilityOf(d, today).eligible());
        String city = r.getCity().toLowerCase(Locale.ROOT);
        Comparator<BloodDonorProfile> order;
        if (r.getLatitude() != null) {
            order = Comparator.comparing((BloodDonorProfile d) -> RescueSupport.distanceKm(r.getLatitude(),
                    r.getLongitude(), d.getLatitude(), d.getLongitude()),
                    Comparator.nullsLast(Comparator.<Double>naturalOrder()));
        } else {
            order = Comparator.comparingInt((BloodDonorProfile d) ->
                    city.equals(d.getCity().toLowerCase(Locale.ROOT)) ? 0 : 1);
        }
        candidates.sort(order);
        Map<Long, BloodDonorProfile> byOwner = new LinkedHashMap<>();
        for (BloodDonorProfile d : candidates) {
            if (byOwner.size() >= MAX_NOTIFIED) {
                break;
            }
            byOwner.putIfAbsent(d.getOwner().getId(), d);
        }
        String title = "Blood needed: " + r.getUrgency().name().toLowerCase() + " " + r.getSpecies().name().toLowerCase()
                + " (" + label(r.getBloodTypeNeeded()) + ")";
        for (BloodDonorProfile d : byOwner.values()) {
            User owner = d.getOwner();
            String body = r.getClinicName() + ", " + r.getCity() + ". Needed by " + when.format(r.getNeededBy())
                    + ". Your donor " + d.getPet().getName() + " is a match.";
            RescueSupport.notifySafely(() -> notifications.notify(owner, NotificationType.BLOOD_REQUEST, title, body,
                    "/blood/board"));
        }
        log.info("Blood request {} notified {} donor owner(s)", r.getId(), byOwner.size());
    }

    private Map<Long, List<ResponseView>> responsesFor(List<BloodRequest> list) {
        if (list.isEmpty()) {
            return Map.of();
        }
        return responses.findForRequests(list.stream().map(BloodRequest::getId).toList()).stream()
                .map(this::toResponseView)
                .collect(Collectors.groupingBy(ResponseView::requestId, LinkedHashMap::new, Collectors.toList()));
    }

    ResponseView toResponseView(BloodResponse x) {
        BloodDonorProfile d = x.getDonorProfile();
        Pet p = d.getPet();
        return new ResponseView(x.getId(), x.getRequest().getId(), d.getId(), p.getName(),
                UploadUrls.current(p.getPhotoUrl()), d.getSpecies(), d.getBloodType(), d.getWeightKg(),
                d.getAgeYears(), d.getCity(), d.getArea(), BloodDonorService.eligibilityOf(d, today()),
                x.getMessage(), x.getStatus(), x.isInvited(), x.isConfirmedByDonor(), x.getCreatedAt());
    }

    private RequestView toRequestView(BloodRequest r, User viewer, List<ResponseView> all, List<ResponseView> mine) {
        boolean requester = RescueSupport.same(r.getRequester(), viewer);
        boolean accepted = mine.stream().anyMatch(x -> x.status() == BloodResponseStatus.ACCEPTED);
        int count = (int) all.stream().filter(x -> ACTIVE.contains(x.status())).count();
        return new RequestView(r.getId(), requester ? r.getPatientPetId() : null, r.getSpecies(),
                r.getBloodTypeNeeded(), r.getUrgency(), r.getClinicName(), r.getCity(), r.getArea(),
                requester ? r.getLatitude() : RescueSupport.round2(r.getLatitude()),
                requester ? r.getLongitude() : RescueSupport.round2(r.getLongitude()), r.getNeededBy(),
                r.getUnitsNeeded(), requester || accepted ? r.getContactPhone() : null, r.getNote(), r.getStatus(),
                requester, RescueSupport.firstName(r.getRequester()), count, requester ? all : List.of(), mine,
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private static RequestView withCount(RequestView v, int count) {
        return new RequestView(v.id(), v.patientPetId(), v.species(), v.bloodTypeNeeded(), v.urgency(), v.clinicName(),
                v.city(), v.area(), v.latitude(), v.longitude(), v.neededBy(), v.unitsNeeded(), v.contactPhone(),
                v.note(), v.status(), v.mine(), v.requesterFirstName(), count, v.responses(), v.myResponses(),
                v.createdAt(), v.updatedAt());
    }

    static String label(String type) {
        return switch (type) {
            case BloodRules.DOG_POSITIVE -> "DEA 1.1+";
            case BloodRules.DOG_NEGATIVE -> "DEA 1.1-";
            case BloodRules.UNKNOWN -> "type unknown";
            case BloodRules.ANY -> "any type";
            default -> "type " + type;
        };
    }
}
