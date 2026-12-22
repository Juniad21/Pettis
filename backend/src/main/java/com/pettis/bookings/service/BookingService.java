// Bookings; only the owner and the provider can change them.
// Feature: Services and Bookings.
package com.pettis.bookings.service;

import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.bookings.dto.ServiceDtos.*;
import com.pettis.bookings.model.Booking;
import com.pettis.bookings.model.BookingStatus;
import com.pettis.bookings.model.ProviderReview;
import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.bookings.repository.BookingRepository;
import com.pettis.bookings.repository.ProviderReviewRepository;
import com.pettis.bookings.repository.ServiceOfferingRepository;
import com.pettis.bookings.repository.ServiceProviderRepository;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.ServiceRateLimiter;
import com.pettis.common.ratelimit.ServiceRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.televet.service.VetProfileService;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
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
 * Booking requests for vet clinic, grooming and training services (Module 3, Zarif). An owner requests an offering
 * for one of their pets; the provider confirms (optionally at another time), declines, or completes it; the owner
 * may cancel while it is open and review it once after completion.
 * <p>
 * A booking is visible only to its owner and its provider; to anyone else it is a 404. Role checks happen here.
 * Notifications go through NotificationCenter inside try/catch, so a notification problem never blocks the action.
 * The rate limit is checked last, after every other check.
 */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    public static final String NOT_FOUND = "Booking not found";
    public static final int MAX_OPEN_PER_OWNER = 5;
    public static final int MAX_DAYS_AHEAD = 90;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;
    /** Longest offering; bounds the overlap query. */
    private static final Duration MAX_DURATION = Duration.ofMinutes(480);
    public static final Set<BookingStatus> OPEN = EnumSet.of(BookingStatus.REQUESTED, BookingStatus.CONFIRMED);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Dhaka"));

    private final BookingRepository bookings;
    private final ServiceProviderRepository providers;
    private final ServiceOfferingRepository offerings;
    private final ProviderReviewRepository reviews;
    private final PetRepository pets;
    private final ServiceProviderService providerService;
    private final NotificationCenter notifications;
    private final ServiceRateLimiter limiter;

    public BookingService(BookingRepository bookings, ServiceProviderRepository providers,
                          ServiceOfferingRepository offerings, ProviderReviewRepository reviews, PetRepository pets,
                          ServiceProviderService providerService, NotificationCenter notifications,
                          ServiceRateLimiter limiter) {
        this.bookings = bookings;
        this.providers = providers;
        this.offerings = offerings;
        this.reviews = reviews;
        this.pets = pets;
        this.providerService = providerService;
        this.notifications = notifications;
        this.limiter = limiter;
    }

    // ---------- owner: request, cancel, review ----------

    @Transactional
    public BookingView create(User user, CreateBookingRequest req) {
        if (user.getRole() == AccountRole.PROVIDER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Provider accounts cannot book services");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.providerId() == null) {
            problems.put("providerId", "Please choose a provider");
        }
        if (req.offeringId() == null) {
            problems.put("offeringId", "Please choose a service");
        }
        if (req.petId() == null) {
            problems.put("petId", "Please choose one of your pets");
        }
        Instant now = Instant.now();
        if (req.preferredTime() == null) {
            problems.put("preferredTime", "Choose a date and time");
        } else if (!req.preferredTime().isAfter(now)) {
            problems.put("preferredTime", "Preferred time must be in the future");
        } else if (req.preferredTime().isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            problems.put("preferredTime", "Preferred time must be within " + MAX_DAYS_AHEAD + " days");
        }
        String notes = VetProfileService.trim(req.notes());
        if (notes != null && notes.length() > 500) {
            problems.put("notes", "Notes must be at most 500 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Pet pet = pets.findByIdAndOwner(req.petId(), user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        ServiceProvider provider = providers.findById(req.providerId())
                .orElseThrow(() -> ApiException.notFound(ServiceProviderService.PROVIDER_NOT_FOUND));
        if (!ServiceProviderService.DISCOVERABLE.contains(provider.getType())) {
            throw ApiException.notFound(ServiceProviderService.PROVIDER_NOT_FOUND);
        }
        if (!provider.isActive()) {
            throw new CareFieldException("providerId", "This provider is not taking bookings right now");
        }
        if (provider.getUser().getId().equals(user.getId())) {
            throw ApiException.badRequest("You cannot book your own service");
        }
        ServiceOffering offering = offerings.findByIdAndProvider(req.offeringId(), provider)
                .orElseThrow(() -> ApiException.notFound(ServiceProviderService.OFFERING_NOT_FOUND));
        if (!offering.isActive()) {
            throw new CareFieldException("offeringId", "This service is no longer offered");
        }
        if (bookings.countByOwnerAndStatusIn(user, OPEN) >= MAX_OPEN_PER_OWNER) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_OPEN_PER_OWNER
                    + " open bookings. Wait for one to finish or cancel one first.");
        }
        if (bookings.existsByPetAndOfferingAndPreferredTimeAndStatusIn(pet, offering, req.preferredTime(), OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You already requested this service for " + pet.getName() + " at that time");
        }
        limiter.check(Action.BOOKING_REQUEST, user.getId());

        Booking b = new Booking();
        b.setOwner(user);
        b.setProvider(provider);
        b.setOffering(offering);
        b.setPet(pet);
        b.setPreferredTime(req.preferredTime());
        b.setNotes(notes);
        b.setStatus(BookingStatus.REQUESTED);
        b.setPriceQuoted(offering.getPrice());
        b = bookings.saveAndFlush(b);

        User providerUser = provider.getUser();
        Long bookingId = b.getId();
        String body = VetProfileService.firstName(user.getFullName()) + " requested " + offering.getName() + " for "
                + pet.getName() + " on " + WHEN.format(req.preferredTime());
        notifySafely(() -> notifications.notify(providerUser, NotificationType.BOOKING_REQUEST,
                "New booking request", body, providerLink(bookingId)));
        return toView(b, user, null);
    }

    @Transactional
    public BookingView cancel(User user, Long id) {
        Booking b = loadForParticipant(user, id);
        if (!isOwner(b, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can cancel a booking");
        }
        if (!OPEN.contains(b.getStatus())) {
            throw ApiException.badRequest("Only requested or confirmed bookings can be cancelled");
        }
        b.setStatus(BookingStatus.CANCELLED);
        b = bookings.saveAndFlush(b);
        Booking saved = b;
        notifySafely(() -> notifications.notify(saved.getProvider().getUser(), NotificationType.BOOKING_UPDATE,
                "Booking cancelled", VetProfileService.firstName(saved.getOwner().getFullName()) + " cancelled "
                        + saved.getOffering().getName() + " for " + saved.getPet().getName(),
                providerLink(saved.getId())));
        return toView(b, user, null);
    }

    @Transactional
    public BookingView review(User user, Long id, ReviewRequest req) {
        Booking b = loadForParticipant(user, id);
        if (!isOwner(b, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can review a booking");
        }
        if (b.getStatus() != BookingStatus.COMPLETED) {
            throw ApiException.badRequest("You can review a booking once it is completed");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.stars() == null || req.stars() < 1 || req.stars() > 5) {
            problems.put("stars", "Choose between 1 and 5 stars");
        }
        String comment = VetProfileService.trim(req.comment());
        if (comment != null && comment.length() > 500) {
            problems.put("comment", "Comment must be at most 500 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        if (reviews.existsByBookingId(b.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already reviewed this booking");
        }
        ProviderReview r = new ProviderReview();
        r.setBooking(b);
        r.setProvider(b.getProvider());
        r.setOwner(user);
        r.setStars(req.stars());
        r.setComment(comment);
        try {
            r = reviews.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already reviewed this booking");
        }
        ServiceProvider sp = b.getProvider();
        Double avg = reviews.averageForProvider(sp);
        sp.setAverageRating(avg == null ? 0 : avg);
        sp.setRatingCount((int) reviews.countByProvider(sp));
        providers.saveAndFlush(sp);
        return toView(b, user, r);
    }

    // ---------- provider: confirm, decline, complete ----------

    @Transactional
    public BookingView confirm(User user, Long id, ConfirmBookingRequest req) {
        Booking b = loadForProvider(user, id);
        if (b.getStatus() != BookingStatus.REQUESTED) {
            throw ApiException.badRequest("Only a requested booking can be confirmed");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        Instant now = Instant.now();
        Instant time = req == null || req.confirmedTime() == null ? b.getPreferredTime() : req.confirmedTime();
        if (!time.isAfter(now)) {
            problems.put("confirmedTime", req == null || req.confirmedTime() == null
                    ? "The requested time has passed. Choose a new time."
                    : "Confirmed time must be in the future");
        } else if (time.isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            problems.put("confirmedTime", "Confirmed time must be within " + MAX_DAYS_AHEAD + " days");
        }
        String note = req == null ? null : VetProfileService.trim(req.providerNote());
        if (note != null && note.length() > 300) {
            problems.put("providerNote", "Note must be at most 300 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        // Serialise confirmations of this provider so two overlapping ones cannot both pass the check
        ServiceProvider sp = providers.findByIdForUpdate(b.getProvider().getId())
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        Instant end = time.plus(Duration.ofMinutes(b.getOffering().getDurationMinutes()));
        boolean clash = bookings.findConfirmedStartingBetween(sp, BookingStatus.CONFIRMED, b.getId(),
                        time.minus(MAX_DURATION), end).stream()
                .anyMatch(o -> o.getConfirmedTime().plus(Duration.ofMinutes(o.getOffering().getDurationMinutes()))
                        .isAfter(time));
        if (clash) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "You already have a confirmed booking at that time. Choose another time.");
        }
        b.setStatus(BookingStatus.CONFIRMED);
        b.setConfirmedTime(time);
        b.setProviderNote(note);
        b = bookings.saveAndFlush(b);
        boolean moved = !time.equals(b.getPreferredTime());
        notifyOwner(b, "Booking confirmed", b.getProvider().getBusinessName() + " confirmed "
                + b.getOffering().getName() + " for " + b.getPet().getName() + " on " + WHEN.format(time)
                + (moved ? " (a different time than you asked)" : "") + (note == null ? "." : ": " + note));
        return toView(b, user, null);
    }

    @Transactional
    public BookingView decline(User user, Long id, DeclineBookingRequest req) {
        Booking b = loadForProvider(user, id);
        if (b.getStatus() != BookingStatus.REQUESTED) {
            throw ApiException.badRequest("Only a requested booking can be declined");
        }
        String note = req == null ? null : VetProfileService.trim(req.providerNote());
        if (note != null && note.length() > 300) {
            throw new CareFieldException("providerNote", "Reason must be at most 300 characters");
        }
        b.setStatus(BookingStatus.DECLINED);
        b.setProviderNote(note);
        b = bookings.saveAndFlush(b);
        notifyOwner(b, "Booking declined", b.getProvider().getBusinessName() + " declined "
                + b.getOffering().getName() + " for " + b.getPet().getName() + (note == null ? "." : ": " + note));
        return toView(b, user, null);
    }

    @Transactional
    public BookingView complete(User user, Long id) {
        Booking b = loadForProvider(user, id);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("Only a confirmed booking can be completed");
        }
        b.setStatus(BookingStatus.COMPLETED);
        b = bookings.saveAndFlush(b);
        notifyOwner(b, "Booking completed", b.getProvider().getBusinessName() + " marked "
                + b.getOffering().getName() + " for " + b.getPet().getName()
                + " as completed. You can leave a review now.");
        return toView(b, user, null);
    }

    // ---------- both sides: list, detail ----------

    /** An owner sees their bookings, a provider the ones addressed to them. Newest activity first. */
    @Transactional(readOnly = true)
    public BookingPage list(User user, String status, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        BookingStatus st = null;
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            try {
                st = BookingStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("status", "Unknown status");
            }
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        PageRequest pr = PageRequest.of(p, n);
        Page<Booking> found;
        if (user.getRole() == AccountRole.PROVIDER) {
            ServiceProvider sp = providerService.requireProvider(user);
            found = st == null ? bookings.findForProvider(sp, pr) : bookings.findForProviderAndStatus(sp, st, pr);
        } else {
            found = st == null ? bookings.findForOwner(user, pr) : bookings.findForOwnerAndStatus(user, st, pr);
        }
        List<Long> ids = found.getContent().stream().map(Booking::getId).toList();
        Map<Long, ProviderReview> byBooking = ids.isEmpty() ? Map.of()
                : reviews.findForBookings(ids).stream()
                        .collect(Collectors.toMap(r -> r.getBooking().getId(), Function.identity(), (a, c) -> a));
        List<BookingView> items = found.getContent().stream()
                .map(b -> toView(b, user, byBooking.get(b.getId())))
                .toList();
        return new BookingPage(items, p, n, found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BookingView get(User user, Long id) {
        Booking b = loadForParticipant(user, id);
        List<ProviderReview> r = reviews.findForBookings(List.of(b.getId()));
        return toView(b, user, r.isEmpty() ? null : r.get(0));
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: access check, only the owner and the provider, others get 404 =====
    /** The booking if the caller is its owner or its provider; a 404 for anyone else. */
    private Booking loadForParticipant(User user, Long id) {
        Booking b = bookings.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isOwner(b, user) && !isProvider(b, user)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return b;
    }

    // ===== IMPORTANT: access check, only the booked provider, others get 404 =====
    /** Provider accounts only (403), then the caller's own bookings only (404). */
    private Booking loadForProvider(User user, Long id) {
        providerService.requireProvider(user);
        Booking b = bookings.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isProvider(b, user)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return b;
    }

    private static boolean isOwner(Booking b, User user) {
        return b.getOwner().getId().equals(user.getId());
    }

    private static boolean isProvider(Booking b, User user) {
        return b.getProvider().getUser().getId().equals(user.getId());
    }

    /**
     * review: the booking's review if the caller already has it, otherwise it is looked up here (null means none).
     */
    private BookingView toView(Booking b, User viewer, ProviderReview review) {
        boolean owner = isOwner(b, viewer);
        ProviderReview r = review;
        if (r == null && b.getStatus() == BookingStatus.COMPLETED && b.getId() != null) {
            List<ProviderReview> found = reviews.findForBookings(List.of(b.getId()));
            r = found.isEmpty() ? null : found.get(0);
        }
        Pet pet = b.getPet();
        ServiceProvider sp = b.getProvider();
        ServiceOffering o = b.getOffering();
        BookingStatus st = b.getStatus();
        BookingReview rv = r == null ? null : new BookingReview(r.getStars(), r.getComment(), r.getCreatedAt());
        return new BookingView(b.getId(), st.name(), owner ? "OWNER" : "PROVIDER",
                new BookingPetBrief(pet.getId(), pet.getName(), pet.getSpecies(),
                        UploadUrls.current(pet.getPhotoUrl())),
                new BookingProviderBrief(sp.getId(), sp.getBusinessName(), sp.getType().name(), sp.getCity(),
                        sp.getAddress(), sp.getPhone(), UploadUrls.current(sp.getPhotoUrl())),
                new BookingOfferingBrief(o.getId(), o.getName(), o.getDurationMinutes(), o.isActive()),
                b.getOwner().getFullName(), owner ? sp.getUser().getId() : b.getOwner().getId(),
                b.getPreferredTime(), b.getConfirmedTime(), b.getNotes(),
                b.getProviderNote(), b.getPriceQuoted(), b.getCreatedAt(), b.getUpdatedAt(), rv,
                owner && OPEN.contains(st),
                owner && st == BookingStatus.COMPLETED && r == null,
                !owner && st == BookingStatus.REQUESTED,
                !owner && st == BookingStatus.REQUESTED,
                !owner && st == BookingStatus.CONFIRMED);
    }

    private void notifyOwner(Booking b, String title, String body) {
        User owner = b.getOwner();
        String link = "/bookings?booking=" + b.getId();
        notifySafely(() -> notifications.notify(owner, NotificationType.BOOKING_UPDATE, title, body, link));
    }

    /** The booking id in the link tells the Message button on the notification which booking it is about. */
    private static String providerLink(Long bookingId) {
        return "/provider/bookings?booking=" + bookingId;
    }

    private static void notifySafely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Booking notification failed: {}", e.getMessage());
        }
    }
}
