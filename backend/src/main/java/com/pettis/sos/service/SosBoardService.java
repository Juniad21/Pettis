// Shows open SOS requests to others and handles help offers.
// Feature: Emergency SOS.
package com.pettis.sos.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.SosOfferRateLimiter;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.sos.dto.SosBoardDtos.*;
import com.pettis.sos.dto.SosDtos.SosResponse;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.repository.SosOfferRepository;
import com.pettis.sos.repository.SosRequestRepository;
import com.pettis.sos.service.SosService.InvalidSosException;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Community SOS board (Module 2, Moinuddin): every logged-in user sees other users' OPEN (younger than 48 hours) and
 * ACKNOWLEDGED requests, can offer help while a request is OPEN, and the owner accepts one offer.
 * <p>
 * PRIVACY: strangers only ever get SosBoardItem (first name, approximate area, coordinates rounded to 2 decimals).
 * The exact address, coordinates, landmark, contact name and phone go to the owner and, while the request is
 * ACKNOWLEDGED, to the accepted responder. A request a viewer may not see is a 404.
 */
@Service
public class SosBoardService {

    private static final Logger log = LoggerFactory.getLogger(SosBoardService.class);

    public static final Duration OPEN_ON_BOARD_FOR = Duration.ofHours(48);
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final Set<SosStatus> BOARD_STATUSES = EnumSet.of(SosStatus.OPEN, SosStatus.ACKNOWLEDGED);
    public static final Set<SosOfferStatus> ACTIVE_OFFER = EnumSet.of(SosOfferStatus.PENDING, SosOfferStatus.ACCEPTED);

    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_RESPONDER = "RESPONDER";
    public static final String ROLE_VIEWER = "VIEWER";

    private final SosRequestRepository requests;
    private final SosOfferRepository offers;
    private final SosService sosService;
    private final NotificationService notifications;
    private final SosOfferRateLimiter limiter;
    private final AppProperties props;
    private final Supplier<Instant> clock;

    @Autowired
    public SosBoardService(SosRequestRepository requests, SosOfferRepository offers, SosService sosService,
                           NotificationService notifications, SosOfferRateLimiter limiter, AppProperties props) {
        this(requests, offers, sosService, notifications, limiter, props, Instant::now);
    }

    /** For tests. */
    public SosBoardService(SosRequestRepository requests, SosOfferRepository offers, SosService sosService,
                           NotificationService notifications, SosOfferRateLimiter limiter, AppProperties props,
                           Supplier<Instant> clock) {
        this.requests = requests;
        this.offers = offers;
        this.sosService = sosService;
        this.notifications = notifications;
        this.limiter = limiter;
        this.props = props;
        this.clock = clock;
    }

    // ---------- board ----------

    /** Other users' requests, most urgent first, then newest. All filters are optional; page is 0-based. */
    @Transactional(readOnly = true)
    public SosBoardPage board(User viewer, SosAssistanceType type, SosUrgency urgency, SosStatus status, String q,
                              Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (status != null && !BOARD_STATUSES.contains(status)) {
            problems.put("status", "The board only shows OPEN and ACKNOWLEDGED requests");
        }
        if (q != null && q.length() > 100) {
            problems.put("q", "Search must be at most 100 characters");
        }
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_PAGE_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_PAGE_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!problems.isEmpty()) {
            throw new InvalidSosException(problems);
        }

        Page<SosRequest> found = requests.findBoard(viewer,
                status == null ? BOARD_STATUSES : EnumSet.of(status),
                type == null ? EnumSet.allOf(SosAssistanceType.class) : EnumSet.of(type),
                urgency == null ? EnumSet.allOf(SosUrgency.class) : EnumSet.of(urgency),
                openSince(clock.get()), likePattern(q), PageRequest.of(p, n));
        return new SosBoardPage(toItems(viewer, found.getContent()), p, n, found.getTotalElements(),
                found.getTotalPages());
    }

    /**
     * One request as the viewer may see it: the owner and the responder get more (see toBoardDetail). Anyone else
     * sees it while it is on the board, or if they have offered help on it; otherwise 404.
     */
    @Transactional(readOnly = true)
    public SosBoardDetail detail(User viewer, Long id) {
        SosRequest s = requests.findBoardItem(id).orElseThrow(SosBoardService::requestNotFound);
        List<SosOffer> all = offers.findForRequest(s.getId());
        requireVisible(s, viewer, all);
        return toBoardDetail(s, viewer, all, clock.get());
    }

    // ---------- offers ----------

    /** Offers help on someone else's OPEN request. One active (PENDING or ACCEPTED) offer per helper per request. */
    @Transactional
    public MyOfferItem offer(User helper, Long id, CreateOfferRequest req) {
        SosRequest s = requests.findBoardItem(id).orElseThrow(SosBoardService::requestNotFound);
        if (SosPrivacy.sameUser(s.getOwner(), helper)) {
            throw ApiException.badRequest("You cannot offer help on your own SOS request");
        }
        List<SosOffer> all = offers.findForRequest(s.getId());
        requireVisible(s, helper, all);
        if (s.getStatus() != SosStatus.OPEN || !isOnBoard(s, clock.get())) {
            throw new ApiException(HttpStatus.CONFLICT, "This SOS request is no longer taking offers");
        }
        if (all.stream().anyMatch(o -> SosPrivacy.sameUser(o.getHelper(), helper)
                && ACTIVE_OFFER.contains(o.getStatus()))) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already offered help on this request");
        }
        limiter.check(helper.getId()); // last, so a refused offer never uses up the hourly quota

        SosOffer o = new SosOffer();
        o.setSosRequest(s);
        o.setHelper(helper);
        o.setMessage(blankToNull(req == null ? null : req.message()));
        o.setEtaMinutes(req == null ? null : req.etaMinutes());
        o.setStatus(SosOfferStatus.PENDING);
        SosOffer saved = offers.saveAndFlush(o);

        notifyOwnerOfOffer(s, saved);
        long active = all.stream().filter(x -> ACTIVE_OFFER.contains(x.getStatus())).count() + 1;
        return new MyOfferItem(toOfferView(saved), toBoardItem(s, active, true));
    }

    /** The helper takes back a PENDING offer. Someone else's offer is a 404. */
    @Transactional
    public SosOfferView withdraw(User helper, Long id, Long offerId) {
        SosOffer o = offers.findByIdAndRequestId(offerId, id)
                .filter(x -> SosPrivacy.sameUser(x.getHelper(), helper))
                .orElseThrow(() -> ApiException.notFound("Offer not found"));
        if (o.getStatus() != SosOfferStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Only a pending offer can be withdrawn");
        }
        o.setStatus(SosOfferStatus.WITHDRAWN);
        return toOfferView(offers.saveAndFlush(o));
    }

    /**
     * The owner accepts one PENDING offer: the request becomes ACKNOWLEDGED with that helper as responder, the
     * offer ACCEPTED and every other PENDING offer DECLINED. Only the owner: anyone else gets a 404.
     */
    @Transactional
    public SosResponse accept(User owner, Long id, Long offerId) {
        SosRequest s = sosService.find(owner, id);
        SosOffer chosen = offers.findByIdAndRequestId(offerId, s.getId())
                .orElseThrow(() -> ApiException.notFound("Offer not found"));
        if (s.getRespondingUser() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already accepted a helper for this request");
        }
        if (s.getStatus() != SosStatus.OPEN && s.getStatus() != SosStatus.ACKNOWLEDGED) {
            throw new ApiException(HttpStatus.CONFLICT, "This SOS request is closed");
        }
        if (chosen.getStatus() != SosOfferStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Only a pending offer can be accepted");
        }

        Instant now = clock.get();
        chosen.setStatus(SosOfferStatus.ACCEPTED);
        offers.saveAndFlush(chosen);
        for (SosOffer o : offers.findForRequest(s.getId())) {
            if (!o.getId().equals(chosen.getId()) && o.getStatus() == SosOfferStatus.PENDING) {
                o.setStatus(SosOfferStatus.DECLINED);
                offers.saveAndFlush(o);
            }
        }
        s.setStatus(SosStatus.ACKNOWLEDGED);
        s.setRespondingUser(chosen.getHelper());
        s.setAcceptedAt(now);
        SosRequest saved = requests.saveAndFlush(s);

        notifyHelperAccepted(saved, chosen);
        return sosService.ownerView(saved);
    }

    /** The helper's offers, newest first, with each request in its board version. */
    @Transactional(readOnly = true)
    public List<MyOfferItem> myOffers(User helper) {
        List<SosOffer> mine = offers.findForHelper(helper);
        if (mine.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = activeOfferCounts(
                mine.stream().map(o -> o.getSosRequest().getId()).distinct().toList());
        Set<Long> activeByMe = new HashSet<>();
        mine.stream().filter(o -> ACTIVE_OFFER.contains(o.getStatus()))
                .forEach(o -> activeByMe.add(o.getSosRequest().getId()));
        return mine.stream()
                .map(o -> new MyOfferItem(toOfferView(o), toBoardItem(o.getSosRequest(),
                        counts.getOrDefault(o.getSosRequest().getId(), 0L),
                        activeByMe.contains(o.getSosRequest().getId()))))
                .toList();
    }

    /** After RESOLVED the owner may leave a short thank-you note, shown on the request. */
    @Transactional
    public SosResponse thankYou(User owner, Long id, ThankYouRequest req) {
        SosRequest s = sosService.find(owner, id);
        if (s.getStatus() != SosStatus.RESOLVED) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You can leave a thank-you note once the request is resolved");
        }
        s.setThankYouNote(blankToNull(req.note()));
        return sosService.ownerView(requests.saveAndFlush(s));
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: access check, closed requests stay private =====
    private void requireVisible(SosRequest s, User viewer, List<SosOffer> all) {
        boolean owner = SosPrivacy.sameUser(s.getOwner(), viewer);
        boolean responder = SosPrivacy.sameUser(s.getRespondingUser(), viewer);
        boolean offered = all.stream().anyMatch(o -> SosPrivacy.sameUser(o.getHelper(), viewer));
        if (!owner && !responder && !offered && !isOnBoard(s, clock.get())) {
            throw requestNotFound();
        }
    }

    private List<SosBoardItem> toItems(User viewer, List<SosRequest> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(SosRequest::getId).toList();
        Map<Long, Long> counts = activeOfferCounts(ids);
        Set<Long> mine = new HashSet<>(offers.requestIdsOfferedBy(viewer, ids, ACTIVE_OFFER));
        return list.stream()
                .map(s -> toBoardItem(s, counts.getOrDefault(s.getId(), 0L), mine.contains(s.getId())))
                .toList();
    }

    private Map<Long, Long> activeOfferCounts(List<Long> ids) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : offers.countByRequestIds(ids, ACTIVE_OFFER)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    /** Bell, phone push and email in one call (only the push in unit tests). */
    private void tell(User user, String title, String message, String path, String tags) {
        if (center == null) {
            notifications.send(user.getNtfyTopic(), title, message, PublicLinks.page(props, path), tags);
            return;
        }
        // Loaded here, while the session is open: the background work only gets plain values
        user.getNtfyTopic();
        NotificationCenter.afterCommit(
                () -> center.alert(user, NotificationType.SOS_UPDATE, title, message, path, null, tags));
    }

    /** The ntfy topic is the owner's private one; the message carries no phone number or address. */
    private void notifyOwnerOfOffer(SosRequest s, SosOffer o) {
        try {
            String eta = o.getEtaMinutes() == null ? "" : " (about " + o.getEtaMinutes() + " min away)";
            String message = SosPrivacy.firstName(o.getHelper(), "Someone") + " offered to help with your SOS for "
                    + s.getPetName() + eta + (o.getMessage() == null ? "." : ": " + o.getMessage())
                    + " Open Pettis to accept the offer.";
            tell(s.getOwner(), "Pettis: help offered", message, "/sos/" + s.getId(), "raising_hand,dog");
        } catch (Exception e) {
            log.warn("SOS offer notification failed for request {}: {}", s.getId(), e.getMessage());
        }
    }

    /** ntfy topics can be read by anyone who knows them, so the address and phone stay in the app. */
    private void notifyHelperAccepted(SosRequest s, SosOffer o) {
        try {
            String message = SosPrivacy.firstName(s.getOwner(), "The owner") + " accepted your offer to help "
                    + s.getPetName() + ". Open Pettis to see the address and phone number.";
            tell(o.getHelper(), "Pettis: your help was accepted", message, "/sos/board/" + s.getId(),
                    "white_check_mark,dog");
        } catch (Exception e) {
            log.warn("SOS accept notification failed for request {}: {}", s.getId(), e.getMessage());
        }
    }

    // ---------- Pure helpers (unit tested) ----------

    public static Instant openSince(Instant now) {
        return now.minus(OPEN_ON_BOARD_FOR);
    }

    /** The same rule as the board query: ACKNOWLEDGED, or OPEN and not older than 48 hours. */
    public static boolean isOnBoard(SosRequest s, Instant now) {
        if (s.getStatus() == SosStatus.ACKNOWLEDGED) {
            return true;
        }
        return s.getStatus() == SosStatus.OPEN && s.getCreatedAt() != null
                && !s.getCreatedAt().isBefore(openSince(now));
    }

    /** "%" for no search, otherwise a lower-case contains pattern with LIKE wildcards escaped. */
    public static String likePattern(String q) {
        if (q == null || q.isBlank()) {
            return "%";
        }
        String escaped = q.trim().toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** The public version of a request. Never includes the phone, contact name, exact address or coordinates. */
    public static SosBoardItem toBoardItem(SosRequest s, long offersCount, boolean offeredByMe) {
        String area = s.getApproxArea() != null
                ? s.getApproxArea() : SosPrivacy.approximateArea(s.getIncidentAddress());
        return new SosBoardItem(s.getId(), s.getAssistanceType(), s.getUrgency(), s.getStatus(), s.getDescription(),
                s.getPetName(), s.getSpecies(), s.getBreed(), s.getAgeYears(),
                SosPrivacy.firstName(s.getOwner(), "Pet owner"), area,
                SosPrivacy.roundCoordinate(s.getLatitude()), SosPrivacy.roundCoordinate(s.getLongitude()),
                s.getCreatedAt(), offersCount, offeredByMe, s.getRespondingUser() != null);
    }

    public static SosOfferView toOfferView(SosOffer o) {
        return new SosOfferView(o.getId(), SosPrivacy.firstName(o.getHelper(), "A helper"), o.getMessage(),
                o.getEtaMinutes(), o.getStatus(), o.getCreatedAt());
    }

    /**
     * What one viewer sees of a request (offers = every offer on it). The contact details are only filled for the
     * owner, and for the accepted responder while the request is ACKNOWLEDGED (they are hidden again once it is
     * resolved or cancelled).
     */
    public static SosBoardDetail toBoardDetail(SosRequest s, User viewer, List<SosOffer> offers, Instant now) {
        boolean owner = SosPrivacy.sameUser(s.getOwner(), viewer);
        boolean responder = !owner && SosPrivacy.sameUser(s.getRespondingUser(), viewer);
        String role = owner ? ROLE_OWNER : responder ? ROLE_RESPONDER : ROLE_VIEWER;

        SosOffer myOffer = offers.stream()
                .filter(o -> SosPrivacy.sameUser(o.getHelper(), viewer))
                .max(Comparator.comparing(SosOffer::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(SosOffer::getId))
                .orElse(null);
        boolean offeredByMe = myOffer != null && ACTIVE_OFFER.contains(myOffer.getStatus());
        long active = offers.stream().filter(o -> ACTIVE_OFFER.contains(o.getStatus())).count();
        boolean canOffer = !owner && s.getStatus() == SosStatus.OPEN && isOnBoard(s, now) && !offeredByMe;

        SosOffer accepted = offers.stream().filter(o -> o.getStatus() == SosOfferStatus.ACCEPTED).findFirst()
                .orElse(null);
        boolean showResponder = (owner || responder) && s.getRespondingUser() != null;
        boolean showContact = owner || (responder && s.getStatus() == SosStatus.ACKNOWLEDGED);
        SosContactDetails contact = showContact
                ? new SosContactDetails(s.getIncidentAddress(), s.getLatitude(), s.getLongitude(), s.getLandmark(),
                        s.getContactName(), s.getContactPhone())
                : null;

        return new SosBoardDetail(toBoardItem(s, active, offeredByMe), role, canOffer,
                myOffer == null ? null : toOfferView(myOffer),
                showResponder ? SosPrivacy.firstName(s.getRespondingUser(), "A helper") : null,
                showResponder && accepted != null ? accepted.getMessage() : null,
                showResponder && accepted != null ? accepted.getEtaMinutes() : null,
                showResponder ? s.getAcceptedAt() : null, s.getThankYouNote(),
                SosService.firstAidTip(s.getAssistanceType()), contact);
    }

    private static ApiException requestNotFound() {
        return ApiException.notFound("SOS request not found");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
