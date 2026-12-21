// Pet rides; the first transport provider to accept gets the job.
// Feature: Pet Transport.
package com.pettis.transport.service;

import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.bookings.model.ProviderType;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.bookings.repository.ServiceProviderRepository;
import com.pettis.bookings.service.ServiceProviderService;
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
import com.pettis.transport.dto.TransportDtos.*;
import com.pettis.transport.model.TransportRequest;
import com.pettis.transport.model.TransportStatus;
import com.pettis.transport.model.VehiclePreference;
import com.pettis.transport.repository.TransportRequestRepository;
import jakarta.persistence.OptimisticLockException;
import java.math.BigDecimal;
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
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pet transportation (Module 3, Zarif). An owner posts a request for one of their pets; TRANSPORT providers see open
 * requests on the board (without the owner's phone) and the first to accept wins, guarded by the entity's @Version.
 * After accepting, the owner's contact phone is visible to that provider only. Requests whose pickup time passes
 * while still REQUESTED are marked EXPIRED by TransportExpiryJob.
 * <p>
 * A request is visible only to its owner and its accepting provider; to anyone else it is a 404. Notifications go
 * through NotificationCenter inside try/catch. The rate limit is checked last.
 */
@Service
public class TransportService {

    private static final Logger log = LoggerFactory.getLogger(TransportService.class);

    public static final String NOT_FOUND = "Transport request not found";
    public static final String TRANSPORT_ONLY = "Transport provider accounts only";
    public static final String TAKEN = "Another provider already took this request";
    public static final int MAX_OPEN_PER_OWNER = 3;
    public static final int MAX_DAYS_AHEAD = 60;
    public static final int MAX_NOTIFIED = 50;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000");
    public static final Set<TransportStatus> OPEN = EnumSet.of(TransportStatus.REQUESTED, TransportStatus.ACCEPTED);
    private static final Pattern PHONE = Pattern.compile("[0-9+()\\-\\s]{6,20}");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Dhaka"));

    private final TransportRequestRepository requests;
    private final ServiceProviderRepository providers;
    private final PetRepository pets;
    private final ServiceProviderService providerService;
    private final NotificationCenter notifications;
    private final ServiceRateLimiter limiter;

    public TransportService(TransportRequestRepository requests, ServiceProviderRepository providers,
                            PetRepository pets, ServiceProviderService providerService,
                            NotificationCenter notifications, ServiceRateLimiter limiter) {
        this.requests = requests;
        this.providers = providers;
        this.pets = pets;
        this.providerService = providerService;
        this.notifications = notifications;
        this.limiter = limiter;
    }

    // ---------- owner ----------

    @Transactional
    public TransportView create(User user, CreateTransportRequest req) {
        if (user.getRole() == AccountRole.PROVIDER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Provider accounts cannot request pet transport");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.petId() == null) {
            problems.put("petId", "Please choose one of your pets");
        }
        String pickup = VetProfileService.trim(req.pickupAddress());
        if (pickup == null) {
            problems.put("pickupAddress", "Pickup address is required");
        } else if (pickup.length() > 250) {
            problems.put("pickupAddress", "Pickup address must be at most 250 characters");
        }
        ServiceProviderService.checkPoint(req.pickupLat(), req.pickupLng(), "pickupLat", "pickupLng", problems);
        String destination = VetProfileService.trim(req.destinationAddress());
        if (destination == null) {
            problems.put("destinationAddress", "Destination address is required");
        } else if (destination.length() > 250) {
            problems.put("destinationAddress", "Destination address must be at most 250 characters");
        }
        ServiceProviderService.checkPoint(req.destinationLat(), req.destinationLng(), "destinationLat",
                "destinationLng", problems);
        Instant now = Instant.now();
        if (req.pickupTime() == null) {
            problems.put("pickupTime", "Choose a pickup date and time");
        } else if (!req.pickupTime().isAfter(now)) {
            problems.put("pickupTime", "Pickup time must be in the future");
        } else if (req.pickupTime().isAfter(now.plus(Duration.ofDays(MAX_DAYS_AHEAD)))) {
            problems.put("pickupTime", "Pickup time must be within " + MAX_DAYS_AHEAD + " days");
        }
        VehiclePreference vehicle = VehiclePreference.ANY;
        if (req.vehiclePreference() != null && !req.vehiclePreference().isBlank()) {
            try {
                vehicle = VehiclePreference.valueOf(req.vehiclePreference().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("vehiclePreference", "Vehicle must be ANY, AC, OPEN or VAN");
            }
        }
        if (req.petWeightKg() != null && (req.petWeightKg() < 0.1 || req.petWeightKg() > 120)) {
            problems.put("petWeightKg", "Weight must be between 0.1 and 120 kg");
        }
        String needs = VetProfileService.trim(req.specialNeeds());
        if (needs != null && needs.length() > 400) {
            problems.put("specialNeeds", "Special needs must be at most 400 characters");
        }
        BigDecimal budget = req.budgetAmount();
        if (budget != null && !validAmount(budget)) {
            problems.put("budgetAmount", "Budget must be between 0 and 1,000,000 with at most 2 decimals");
        }
        String phone = VetProfileService.trim(req.contactPhone());
        if (phone == null) {
            problems.put("contactPhone", "Contact phone is required");
        } else if (phone.length() < 6 || phone.length() > 20) {
            problems.put("contactPhone", "Phone must be 6 to 20 characters");
        } else if (!PHONE.matcher(phone).matches()) {
            problems.put("contactPhone", "Phone may only contain digits, spaces, +, - and brackets");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Pet pet = pets.findByIdAndOwner(req.petId(), user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        if (requests.countByOwnerAndStatusIn(user, OPEN) >= MAX_OPEN_PER_OWNER) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_OPEN_PER_OWNER
                    + " open transport requests. Wait for one to finish or cancel one first.");
        }
        limiter.check(Action.TRANSPORT_REQUEST, user.getId());

        TransportRequest t = new TransportRequest();
        t.setOwner(user);
        t.setPet(pet);
        t.setPickupAddress(pickup);
        t.setPickupLat(req.pickupLat());
        t.setPickupLng(req.pickupLng());
        t.setDestinationAddress(destination);
        t.setDestinationLat(req.destinationLat());
        t.setDestinationLng(req.destinationLng());
        t.setPickupTime(req.pickupTime());
        t.setVehiclePreference(vehicle);
        t.setNeedsCarrier(Boolean.TRUE.equals(req.needsCarrier()));
        t.setOwnerRidesAlong(Boolean.TRUE.equals(req.ownerRidesAlong()));
        t.setPetWeightKg(req.petWeightKg());
        t.setSpecialNeeds(needs);
        t.setBudgetAmount(budget);
        t.setContactPhone(phone);
        t.setStatus(TransportStatus.REQUESTED);
        t = requests.saveAndFlush(t);

        notifyProvidersInCity(t);
        return toView(t, user);
    }

    @Transactional(readOnly = true)
    public TransportPage mine(User user, String status, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = pageRequest(page, size, problems);
        TransportStatus st = null;
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            try {
                st = TransportStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("status", "Unknown status");
            }
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Page<TransportRequest> found = st == null ? requests.findForOwner(user, pr)
                : requests.findForOwnerAndStatus(user, st, pr);
        return new TransportPage(found.getContent().stream().map(t -> toView(t, user)).toList(),
                pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public TransportView get(User user, Long id) {
        return toView(loadForParticipant(user, id), user);
    }

    @Transactional
    public TransportView cancel(User user, Long id) {
        TransportRequest t = loadForParticipant(user, id);
        if (!isOwner(t, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can cancel a transport request");
        }
        if (!OPEN.contains(t.getStatus())) {
            throw ApiException.badRequest("Only requested or accepted transport can be cancelled");
        }
        t.setStatus(TransportStatus.CANCELLED);
        t = saveOrConflict(t, "This request just changed. Refresh and try again.");
        ServiceProvider sp = t.getAcceptedBy();
        if (sp != null) {
            User providerUser = sp.getUser();
            Long tid = t.getId();
            String body = VetProfileService.firstName(t.getOwner().getFullName()) + " cancelled the transport of "
                    + t.getPet().getName() + " on " + WHEN.format(t.getPickupTime()) + ".";
            notifySafely(() -> notifications.notify(providerUser, NotificationType.TRANSPORT_UPDATE,
                    "Transport cancelled", body, "/transport/" + tid));
        }
        return toView(t, user);
    }

    @Transactional
    public TransportView complete(User user, Long id) {
        TransportRequest t = loadForParticipant(user, id);
        if (!isOwner(t, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can mark transport as completed");
        }
        if (t.getStatus() != TransportStatus.ACCEPTED) {
            throw ApiException.badRequest("Only accepted transport can be completed");
        }
        t.setStatus(TransportStatus.COMPLETED);
        t = saveOrConflict(t, "This request just changed. Refresh and try again.");
        ServiceProvider sp = t.getAcceptedBy();
        if (sp != null) {
            User providerUser = sp.getUser();
            Long tid = t.getId();
            String body = VetProfileService.firstName(t.getOwner().getFullName()) + " marked the transport of "
                    + t.getPet().getName() + " as completed.";
            notifySafely(() -> notifications.notify(providerUser, NotificationType.TRANSPORT_UPDATE,
                    "Transport completed", body, "/transport/" + tid));
        }
        return toView(t, user);
    }

    // ---------- transport provider ----------

    @Transactional(readOnly = true)
    public BoardPage board(User user, String city, Integer page, Integer size) {
        requireTransportProvider(user);
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = pageRequest(page, size, problems);
        String c = city == null ? "" : city.trim();
        if (c.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Instant now = Instant.now();
        // LIKE wildcards are stripped from the city instead of escaped, which keeps the JPQL portable
        String clean = c.toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", "");
        Page<TransportRequest> found = clean.isEmpty()
                ? requests.findBoard(TransportStatus.REQUESTED, now, pr)
                : requests.findBoardInCity(TransportStatus.REQUESTED, now, "%" + clean + "%", pr);
        List<BoardItem> items = found.getContent().stream().map(TransportService::toBoardItem).toList();
        return new BoardPage(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    /** First provider wins: the @Version check turns a lost race into a 409. */
    @Transactional
    public TransportView accept(User user, Long id, AcceptTransportRequest req) {
        ServiceProvider sp = requireTransportProvider(user);
        if (!sp.isActive()) {
            throw ApiException.badRequest("Your profile is paused. Turn it back on to accept jobs.");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.quotedPrice() == null) {
            problems.put("quotedPrice", "Enter your price for this trip");
        } else if (!validAmount(req.quotedPrice())) {
            problems.put("quotedPrice", "Price must be between 0 and 1,000,000 with at most 2 decimals");
        }
        String note = VetProfileService.trim(req.providerNote());
        if (note != null && note.length() > 300) {
            problems.put("providerNote", "Note must be at most 300 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        TransportRequest t = requests.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (t.getStatus() == TransportStatus.ACCEPTED) {
            throw new ApiException(HttpStatus.CONFLICT, TAKEN);
        }
        if (t.getStatus() != TransportStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "This request is no longer open");
        }
        if (!t.getPickupTime().isAfter(Instant.now())) {
            throw ApiException.badRequest("The pickup time of this request has passed");
        }
        if (t.getOwner().getId().equals(user.getId())) {
            throw ApiException.badRequest("You cannot accept your own request");
        }
        t.setStatus(TransportStatus.ACCEPTED);
        t.setAcceptedBy(sp);
        t.setQuotedPrice(req.quotedPrice());
        t.setProviderNote(note);
        t = saveOrConflict(t, TAKEN);

        User owner = t.getOwner();
        Long tid = t.getId();
        String body = sp.getBusinessName() + " will move " + t.getPet().getName() + " on "
                + WHEN.format(t.getPickupTime()) + " for ৳" + t.getQuotedPrice().toPlainString()
                + (note == null ? "." : ": " + note);
        notifySafely(() -> notifications.notify(owner, NotificationType.TRANSPORT_UPDATE,
                "Transport request accepted", body, "/transport/" + tid));
        return toView(t, user);
    }

    @Transactional(readOnly = true)
    public TransportPage accepted(User user, Integer page, Integer size) {
        ServiceProvider sp = requireTransportProvider(user);
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = pageRequest(page, size, problems);
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        Page<TransportRequest> found = requests.findAcceptedBy(sp, pr);
        return new TransportPage(found.getContent().stream().map(t -> toView(t, user)).toList(),
                pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(), found.getTotalPages());
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: role check, only transport providers =====
    private ServiceProvider requireTransportProvider(User user) {
        if (user.getRole() != AccountRole.PROVIDER) {
            throw new ApiException(HttpStatus.FORBIDDEN, TRANSPORT_ONLY);
        }
        ServiceProvider sp = providerService.requireProvider(user);
        if (sp.getType() != ProviderType.TRANSPORT) {
            throw new ApiException(HttpStatus.FORBIDDEN, TRANSPORT_ONLY);
        }
        return sp;
    }

    // ===== IMPORTANT: access check, only the owner and the accepted provider, others get 404 =====
    /** The request if the caller is its owner or its accepting provider; a 404 for anyone else. */
    private TransportRequest loadForParticipant(User user, Long id) {
        TransportRequest t = requests.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isOwner(t, user) && !isAcceptingProvider(t, user)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return t;
    }

    private TransportRequest saveOrConflict(TransportRequest t, String message) {
        try {
            return requests.saveAndFlush(t);
        } catch (OptimisticLockingFailureException | OptimisticLockException e) {
            throw new ApiException(HttpStatus.CONFLICT, message);
        }
    }

    private static boolean isOwner(TransportRequest t, User user) {
        return t.getOwner().getId().equals(user.getId());
    }

    private static boolean isAcceptingProvider(TransportRequest t, User user) {
        return t.getAcceptedBy() != null && t.getAcceptedBy().getUser().getId().equals(user.getId());
    }

    private static boolean validAmount(BigDecimal v) {
        return v.signum() >= 0 && v.compareTo(MAX_AMOUNT) <= 0 && v.scale() <= 2;
    }

    private static PageRequest pageRequest(Integer page, Integer size, Map<String, String> problems) {
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
            p = 0;
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
            n = DEFAULT_SIZE;
        }
        return PageRequest.of(p, n);
    }

    /** TRANSPORT providers whose city name appears in the pickup address, at most MAX_NOTIFIED. Never throws. */
    private void notifyProvidersInCity(TransportRequest t) {
        try {
            String address = t.getPickupAddress().toLowerCase(Locale.ROOT);
            String body = t.getPet().getSpecies() + " pickup on " + WHEN.format(t.getPickupTime()) + " from "
                    + NotificationCenter.clip(t.getPickupAddress(), 80) + " to "
                    + NotificationCenter.clip(t.getDestinationAddress(), 80);
            int sent = 0;
            for (ServiceProvider sp : providers.findActiveByType(ProviderType.TRANSPORT, PageRequest.of(0, 1000))) {
                if (sent >= MAX_NOTIFIED) {
                    break;
                }
                String city = sp.getCity() == null ? "" : sp.getCity().trim().toLowerCase(Locale.ROOT);
                if (city.isEmpty() || !address.contains(city) || sp.getUser().getId().equals(t.getOwner().getId())) {
                    continue;
                }
                User providerUser = sp.getUser();
                notifySafely(() -> notifications.notify(providerUser, NotificationType.TRANSPORT_REQUEST,
                        "New transport request in " + sp.getCity(), body, "/provider/transport"));
                sent++;
            }
        } catch (Exception e) {
            log.warn("Transport request notifications failed: {}", e.getMessage());
        }
    }

    private static BoardItem toBoardItem(TransportRequest t) {
        Pet pet = t.getPet();
        return new BoardItem(t.getId(), pet.getName(), pet.getSpecies(), t.getPetWeightKg(), t.getPickupAddress(),
                t.getDestinationAddress(), t.getPickupTime(), t.getVehiclePreference().name(), t.isNeedsCarrier(),
                t.isOwnerRidesAlong(), t.getSpecialNeeds(), t.getBudgetAmount(),
                VetProfileService.firstName(t.getOwner().getFullName()), t.getCreatedAt());
    }

    private static TransportView toView(TransportRequest t, User viewer) {
        boolean owner = isOwner(t, viewer);
        boolean phoneVisible = owner || isAcceptingProvider(t, viewer);
        Pet pet = t.getPet();
        ServiceProvider sp = t.getAcceptedBy();
        TransportProviderBrief accepted = sp == null ? null
                : new TransportProviderBrief(sp.getId(), sp.getBusinessName(), sp.getCity(), sp.getPhone(),
                        UploadUrls.current(sp.getPhotoUrl()), VetProfileService.round1(sp.getAverageRating()), sp.getRatingCount());
        TransportStatus st = t.getStatus();
        return new TransportView(t.getId(), st.name(), owner ? "OWNER" : "PROVIDER",
                new TransportPetBrief(pet.getId(), pet.getName(), pet.getSpecies(), pet.getBreed(),
                        UploadUrls.current(pet.getPhotoUrl())),
                owner ? t.getOwner().getFullName() : VetProfileService.firstName(t.getOwner().getFullName()),
                t.getPickupAddress(), t.getPickupLat(), t.getPickupLng(), t.getDestinationAddress(),
                t.getDestinationLat(), t.getDestinationLng(), t.getPickupTime(), t.getVehiclePreference().name(),
                t.isNeedsCarrier(), t.isOwnerRidesAlong(), t.getPetWeightKg(), t.getSpecialNeeds(),
                t.getBudgetAmount(), phoneVisible ? t.getContactPhone() : null, accepted, t.getQuotedPrice(),
                t.getProviderNote(), t.getCreatedAt(), t.getUpdatedAt(), owner && OPEN.contains(st),
                owner && st == TransportStatus.ACCEPTED);
    }

    private static void notifySafely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Transport notification failed: {}", e.getMessage());
        }
    }
}
