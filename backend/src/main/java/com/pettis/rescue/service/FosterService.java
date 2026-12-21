// Foster requests and offers.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.RescueRateLimiter;
import com.pettis.common.ratelimit.RescueRateLimiter.Action;
import com.pettis.notifications.model.NotificationType;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.model.FosterOffer;
import com.pettis.rescue.model.FosterOfferStatus;
import com.pettis.rescue.model.FosterRequest;
import com.pettis.rescue.model.FosterStatus;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerStatus;
import com.pettis.rescue.repository.FosterOfferRepository;
import com.pettis.rescue.repository.FosterRequestRepository;
import com.pettis.rescue.repository.VolunteerProfileRepository;
import jakarta.persistence.OptimisticLockException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Foster care (Module 3, Pronoy). Any logged-in user can post a foster request (at most {@value #MAX_OPEN} OPEN) and
 * read the board; VOLUNTEER accounts that can foster offer (one offer per volunteer and request, a repeat is a 409);
 * the poster accepts one offer (the request's @Version lock makes a concurrent change a 409) and every other open
 * offer is declined. Contact phones are shared only between the poster and the matched volunteer. Notifications
 * never block an action; rate limits are checked last.
 */
@Service
public class FosterService {

    public static final int MAX_OPEN = 3;
    static final String NOT_FOUND = "Foster request not found";
    static final String OFFER_NOT_FOUND = "Offer not found";
    static final String CHANGED = "This request just changed. Refresh and try again.";

    private final FosterRequestRepository requests;
    private final FosterOfferRepository offers;
    private final VolunteerProfileRepository volunteers;
    private final RescueCaseService rescueCases;
    private final NotificationCenter notifications;
    private final RescueRateLimiter limiter;

    public FosterService(FosterRequestRepository requests, FosterOfferRepository offers,
                         VolunteerProfileRepository volunteers, RescueCaseService rescueCases,
                         NotificationCenter notifications, RescueRateLimiter limiter) {
        this.requests = requests;
        this.offers = offers;
        this.volunteers = volunteers;
        this.rescueCases = rescueCases;
        this.notifications = notifications;
        this.limiter = limiter;
    }

    @Transactional
    public FosterView create(User user, FosterForm req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String species = RescueSupport.trim(req.species());
        if (species == null) {
            problems.put("species", "Species is required");
        } else if (species.length() > 40) {
            problems.put("species", "Species must be at most 40 characters");
        }
        String description = RescueSupport.trim(req.animalDescription());
        if (description == null || description.length() < 10) {
            problems.put("animalDescription", "Describe the animal (at least 10 characters)");
        } else if (description.length() > 500) {
            problems.put("animalDescription", "Description must be at most 500 characters");
        }
        String care = RescueSupport.trim(req.careNeeded());
        if (care != null && care.length() > 400) {
            problems.put("careNeeded", "Care needed must be at most 400 characters");
        }
        if (req.estimatedDays() == null) {
            problems.put("estimatedDays", "Estimate how many days foster care is needed");
        } else if (req.estimatedDays() < 1 || req.estimatedDays() > 180) {
            problems.put("estimatedDays", "Days must be between 1 and 180");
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
        if (req.rescueCaseId() != null && !rescueCases.isReporter(user, req.rescueCaseId())) {
            problems.put("rescueCaseId", "Choose one of your own rescue cases");
        }
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        if (requests.countByPosterAndStatus(user, FosterStatus.OPEN) >= MAX_OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_OPEN
                    + " open foster requests. Complete or cancel one first.");
        }
        limiter.check(Action.FOSTER_REQUEST, user.getId());
        FosterRequest f = new FosterRequest();
        f.setPoster(user);
        f.setRescueCaseId(req.rescueCaseId());
        f.setSpecies(species);
        f.setAnimalDescription(description);
        f.setCareNeeded(care);
        f.setEstimatedDays(req.estimatedDays());
        f.setCity(city);
        f.setArea(area);
        f.setStatus(FosterStatus.OPEN);
        f = requests.saveAndFlush(f);
        FosterRequest saved = f;
        RescueSupport.notifySafely(() -> notifyFosters(saved));
        return toView(f, user, List.of());
    }

    @Transactional(readOnly = true)
    public Paged<FosterView> board(User user, String species, String city, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (species != null && species.trim().length() > 40) {
            problems.put("species", "Species must be at most 40 characters");
        }
        if (city != null && city.trim().length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Page<FosterRequest> found = requests.findBoard(FosterStatus.OPEN, RescueSupport.like(species),
                RescueSupport.like(city), pr);
        return paged(found, pr, user);
    }

    @Transactional(readOnly = true)
    public Paged<FosterView> mine(User user, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        return paged(requests.findForPoster(user, pr), pr, user);
    }

    @Transactional(readOnly = true)
    public FosterView get(User user, Long id) {
        FosterRequest f = load(id);
        return toView(f, user, offers.findForRequest(f.getId()));
    }

    @Transactional
    public FosterOfferView offer(User user, Long requestId, FosterOfferForm req) {
        RescueSupport.requireVolunteer(user);
        VolunteerProfile profile = volunteers.findByUserId(user.getId()).orElse(null);
        if (profile == null || !profile.isCanFoster()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Only volunteers who can foster can offer. Turn on \"I can foster\" in your profile.");
        }
        String message = req == null ? null : RescueSupport.trim(req.message());
        if (message != null && message.length() > 200) {
            throw new RescueFieldException("message", "Message must be at most 200 characters");
        }
        FosterRequest f = load(requestId);
        if (RescueSupport.same(f.getPoster(), user)) {
            throw ApiException.badRequest("You cannot offer to foster for your own request");
        }
        if (f.getStatus() != FosterStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "This foster request is no longer open");
        }
        boolean already = offers.findForRequest(f.getId()).stream().anyMatch(o -> RescueSupport.same(o.getVolunteer(), user));
        if (already) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already offered to foster this animal");
        }
        limiter.check(Action.FOSTER_OFFER, user.getId());
        FosterOffer o = new FosterOffer();
        o.setFosterRequest(f);
        o.setVolunteer(user);
        o.setMessage(message);
        o.setStatus(FosterOfferStatus.OFFERED);
        try {
            o = offers.saveAndFlush(o);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already offered to foster this animal");
        }
        User poster = f.getPoster();
        Long fid = f.getId();
        String body = RescueSupport.firstName(user) + " (volunteer, " + profile.getCity() + ") offered to foster the "
                + f.getSpecies().toLowerCase(Locale.ROOT) + (message == null ? "." : ": " + message);
        RescueSupport.notifySafely(() -> notifications.notify(poster, NotificationType.FOSTER_UPDATE,
                "New foster offer", body, "/foster/" + fid));
        return toOfferView(o, user, false);
    }

    /** The poster accepts one offer; every other open offer is declined. */
    @Transactional
    public FosterView accept(User user, Long offerId) {
        FosterOffer o = loadForPoster(user, offerId);
        FosterRequest f = o.getFosterRequest();
        if (f.getStatus() != FosterStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "This foster request is no longer open");
        }
        if (o.getStatus() != FosterOfferStatus.OFFERED) {
            throw ApiException.badRequest("Only open offers can be accepted");
        }
        f.setStatus(FosterStatus.MATCHED);
        f.setMatchedVolunteer(o.getVolunteer());
        f = saveOrConflict(f);
        o.setStatus(FosterOfferStatus.ACCEPTED);
        offers.save(o);
        List<FosterOffer> all = offers.findForRequest(f.getId());
        Long fid = f.getId();
        String species = f.getSpecies().toLowerCase(Locale.ROOT);
        for (FosterOffer other : all) {
            if (!other.getId().equals(o.getId()) && other.getStatus() == FosterOfferStatus.OFFERED) {
                other.setStatus(FosterOfferStatus.DECLINED);
                offers.save(other);
                User v = other.getVolunteer();
                RescueSupport.notifySafely(() -> notifications.notify(v, NotificationType.FOSTER_UPDATE,
                        "Foster offer not needed", "Thank you! Another volunteer will foster the " + species + ".",
                        "/foster/" + fid));
            }
        }
        User matched = o.getVolunteer();
        String body = RescueSupport.firstName(user) + " accepted your offer to foster the " + species
                + ". Open the request to see their contact phone.";
        RescueSupport.notifySafely(() -> notifications.notify(matched, NotificationType.FOSTER_UPDATE,
                "You're matched to foster", body, "/foster/" + fid));
        return toView(f, user, all);
    }

    @Transactional
    public FosterOfferView decline(User user, Long offerId) {
        FosterOffer o = loadForPoster(user, offerId);
        if (o.getStatus() != FosterOfferStatus.OFFERED) {
            throw ApiException.badRequest("Only open offers can be declined");
        }
        o.setStatus(FosterOfferStatus.DECLINED);
        o = offers.saveAndFlush(o);
        User v = o.getVolunteer();
        Long fid = o.getFosterRequest().getId();
        RescueSupport.notifySafely(() -> notifications.notify(v, NotificationType.FOSTER_UPDATE,
                "Foster offer declined", "Thank you for offering. The poster chose not to go ahead with your offer.",
                "/foster/" + fid));
        return toOfferView(o, user, false);
    }

    /** The volunteer withdraws; a matched request goes back to OPEN. */
    @Transactional
    public FosterOfferView withdraw(User user, Long offerId) {
        FosterOffer o = offers.findDetail(offerId).filter(x -> RescueSupport.same(x.getVolunteer(), user))
                .orElseThrow(() -> ApiException.notFound(OFFER_NOT_FOUND));
        if (o.getStatus() != FosterOfferStatus.OFFERED && o.getStatus() != FosterOfferStatus.ACCEPTED) {
            throw ApiException.badRequest("Only open or accepted offers can be withdrawn");
        }
        FosterRequest f = o.getFosterRequest();
        if (o.getStatus() == FosterOfferStatus.ACCEPTED) {
            if (f.getStatus() == FosterStatus.COMPLETED) {
                throw ApiException.badRequest("This foster placement is already completed");
            }
            if (f.getStatus() == FosterStatus.MATCHED && RescueSupport.same(f.getMatchedVolunteer(), user)) {
                f.setStatus(FosterStatus.OPEN);
                f.setMatchedVolunteer(null);
                saveOrConflict(f);
            }
        }
        o.setStatus(FosterOfferStatus.WITHDRAWN);
        o = offers.saveAndFlush(o);
        User poster = f.getPoster();
        Long fid = f.getId();
        String body = RescueSupport.firstName(user) + " withdrew their offer to foster the "
                + f.getSpecies().toLowerCase(Locale.ROOT) + ".";
        RescueSupport.notifySafely(() -> notifications.notify(poster, NotificationType.FOSTER_UPDATE,
                "Foster offer withdrawn", body, "/foster/" + fid));
        return toOfferView(o, user, false);
    }

    /** The poster or the matched volunteer; the volunteer's fostersCompleted goes up. */
    @Transactional
    public FosterView complete(User user, Long id) {
        FosterRequest f = load(id);
        boolean poster = RescueSupport.same(f.getPoster(), user);
        boolean matched = RescueSupport.same(f.getMatchedVolunteer(), user);
        if (!poster && !matched) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the poster or the matched volunteer can complete this");
        }
        if (f.getStatus() != FosterStatus.MATCHED) {
            throw ApiException.badRequest("Only matched foster requests can be completed");
        }
        f.setStatus(FosterStatus.COMPLETED);
        f = saveOrConflict(f);
        User volunteer = f.getMatchedVolunteer();
        if (volunteer != null) {
            volunteers.findByUserId(volunteer.getId()).ifPresent(p -> {
                p.setFostersCompleted(p.getFostersCompleted() + 1);
                volunteers.save(p);
            });
        }
        User other = poster ? volunteer : f.getPoster();
        Long fid = f.getId();
        String body = RescueSupport.firstName(user) + " marked the foster care of the "
                + f.getSpecies().toLowerCase(Locale.ROOT) + " as completed. Thank you!";
        if (other != null) {
            RescueSupport.notifySafely(() -> notifications.notify(other, NotificationType.FOSTER_UPDATE,
                    "Foster care completed", body, "/foster/" + fid));
        }
        return toView(f, user, offers.findForRequest(f.getId()));
    }

    @Transactional
    public FosterView cancel(User user, Long id) {
        FosterRequest f = load(id);
        if (!RescueSupport.same(f.getPoster(), user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the poster can cancel this request");
        }
        if (f.getStatus() != FosterStatus.OPEN && f.getStatus() != FosterStatus.MATCHED) {
            throw ApiException.badRequest("Only open or matched requests can be cancelled");
        }
        f.setStatus(FosterStatus.CANCELLED);
        f = saveOrConflict(f);
        List<FosterOffer> all = offers.findForRequest(f.getId());
        Long fid = f.getId();
        String body = RescueSupport.firstName(user) + " cancelled the foster request for the "
                + f.getSpecies().toLowerCase(Locale.ROOT) + ".";
        for (FosterOffer o : all) {
            if (o.getStatus() == FosterOfferStatus.OFFERED || o.getStatus() == FosterOfferStatus.ACCEPTED) {
                User v = o.getVolunteer();
                RescueSupport.notifySafely(() -> notifications.notify(v, NotificationType.FOSTER_UPDATE,
                        "Foster request cancelled", body, "/foster/" + fid));
            }
        }
        return toView(f, user, all);
    }

    // ---------- helpers ----------

    private FosterRequest load(Long id) {
        return requests.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    // ===== IMPORTANT: ownership check, only the person who asked may answer =====
    private FosterOffer loadForPoster(User user, Long offerId) {
        return offers.findDetail(offerId).filter(o -> RescueSupport.same(o.getFosterRequest().getPoster(), user))
                .orElseThrow(() -> ApiException.notFound(OFFER_NOT_FOUND));
    }

    private FosterRequest saveOrConflict(FosterRequest f) {
        try {
            return requests.saveAndFlush(f);
        } catch (OptimisticLockingFailureException | OptimisticLockException e) {
            throw new ApiException(HttpStatus.CONFLICT, CHANGED);
        }
    }

    /** AVAILABLE volunteers who can foster in the same city (at most 30). */
    private void notifyFosters(FosterRequest f) {
        List<VolunteerProfile> found = volunteers.findFostersInCity(VolunteerStatus.AVAILABLE, f.getPoster().getId(),
                f.getCity().toLowerCase(Locale.ROOT), PageRequest.of(0, RescueCaseService.MAX_NOTIFIED));
        Long fid = f.getId();
        String body = f.getSpecies() + " in " + f.getCity() + " needs foster care for about " + f.getEstimatedDays()
                + " day(s): " + f.getAnimalDescription();
        for (VolunteerProfile p : found) {
            User u = p.getUser();
            RescueSupport.notifySafely(() -> notifications.notify(u, NotificationType.FOSTER_UPDATE,
                    "Foster home needed", body, "/foster/" + fid));
        }
    }

    private Paged<FosterView> paged(Page<FosterRequest> found, PageRequest pr, User user) {
        List<FosterView> items = found.getContent().stream().map(f -> {
            List<FosterOffer> list = offers.findForRequest(f.getId());
            return toView(f, user, list);
        }).toList();
        return new Paged<>(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    private FosterView toView(FosterRequest f, User viewer, List<FosterOffer> all) {
        boolean mine = RescueSupport.same(f.getPoster(), viewer);
        boolean matchedWithMe = f.getStatus() != FosterStatus.CANCELLED && RescueSupport.same(f.getMatchedVolunteer(), viewer);
        List<FosterOfferView> visible = all.stream()
                .filter(o -> mine || RescueSupport.same(o.getVolunteer(), viewer))
                .map(o -> toOfferView(o, viewer, mine)).toList();
        int active = (int) all.stream().filter(o -> o.getStatus() == FosterOfferStatus.OFFERED
                || o.getStatus() == FosterOfferStatus.ACCEPTED).count();
        return new FosterView(f.getId(), mine ? f.getRescueCaseId() : null, f.getSpecies(), f.getAnimalDescription(),
                f.getCareNeeded(), f.getEstimatedDays(), f.getCity(), f.getArea(), f.getStatus(),
                RescueSupport.firstName(f.getPoster()), mine,
                f.getMatchedVolunteer() == null ? null : RescueSupport.firstName(f.getMatchedVolunteer()),
                matchedWithMe, matchedWithMe ? f.getPoster().getPhone() : null, active, visible, f.getCreatedAt(),
                f.getUpdatedAt());
    }

    /** forPoster: the volunteer's phone is included once their offer is accepted. */
    private FosterOfferView toOfferView(FosterOffer o, User viewer, boolean forPoster) {
        VolunteerProfile p = volunteers.findByUserId(o.getVolunteer().getId()).orElse(null);
        String phone = null;
        if (forPoster && o.getStatus() == FosterOfferStatus.ACCEPTED
                && o.getFosterRequest().getStatus() != FosterStatus.CANCELLED) {
            phone = p != null && p.getPhone() != null ? p.getPhone() : o.getVolunteer().getPhone();
        }
        return new FosterOfferView(o.getId(), o.getFosterRequest().getId(), o.getVolunteer().getFullName(),
                p == null ? null : p.getCity(), p == null ? 0 : p.getFostersCompleted(),
                p == null ? 0 : p.getFosterCapacity(), phone, o.getMessage(), o.getStatus(),
                RescueSupport.same(o.getVolunteer(), viewer), o.getCreatedAt());
    }
}
