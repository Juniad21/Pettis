// Listings and requests; only the lister can accept one.
// Feature: Pet Adoption.
// FLOW: AdoptionController -> a method here -> AdoptionListingRepository, AdoptionRequestRepository -> toView or toCard -> JSON.
package com.pettis.adoption.service;

import com.pettis.adoption.dto.AdoptionDtos.*;
import com.pettis.adoption.model.AdoptionGender;
import com.pettis.adoption.model.AdoptionListing;
import com.pettis.adoption.model.AdoptionListingStatus;
import com.pettis.adoption.model.AdoptionRequest;
import com.pettis.adoption.model.AdoptionRequestStatus;
import com.pettis.adoption.model.AdoptionSize;
import com.pettis.adoption.model.AdoptionSpecies;
import com.pettis.adoption.repository.AdoptionListingRepository;
import com.pettis.adoption.repository.AdoptionRequestRepository;
import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.UploadFieldException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.CareRateLimiter;
import com.pettis.common.ratelimit.CareRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import com.pettis.petid.repository.PetRepository;
import com.pettis.televet.service.VetProfileService;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Pet Adoption (Module 3): anyone (owner or vet account) can list a pet for adoption, other users send one request
 * each, and the poster accepts one (the listing becomes ADOPTED and every other pending request is declined).
 * <p>
 * PRIVACY: the poster's phone goes only to the poster and to a requester whose request was ACCEPTED. A listing or
 * request someone may not manage is a 404 for them. Rate limits are checked last.
 */
@Service
public class AdoptionService {

    private static final Logger log = LoggerFactory.getLogger(AdoptionService.class);

    public static final String LISTING_NOT_FOUND = "Listing not found";
    public static final String REQUEST_NOT_FOUND = "Request not found";
    // MODIFY: the limits. NewAdoptionPage.js also shows the 5 in its text.
    public static final int MAX_ACTIVE_LISTINGS = 5;
    public static final int MAX_PENDING_REQUESTS = 10;
    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 50;
    public static final Set<AdoptionListingStatus> ACTIVE = EnumSet.of(AdoptionListingStatus.AVAILABLE,
            AdoptionListingStatus.PENDING);
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final AdoptionListingRepository listings;
    private final AdoptionRequestRepository requests;
    private final PetRepository pets;
    private final NotificationCenter notifications;
    private final PhotoStorageService photos;
    private final CareRateLimiter limiter;
    private final AppProperties props;

    public AdoptionService(AdoptionListingRepository listings, AdoptionRequestRepository requests,
                           PetRepository pets, NotificationCenter notifications, PhotoStorageService photos,
                           CareRateLimiter limiter, AppProperties props) {
        this.listings = listings;
        this.requests = requests;
        this.pets = pets;
        this.notifications = notifications;
        this.photos = photos;
        this.limiter = limiter;
        this.props = props;
    }

    // ---------- browse and detail ----------

    @Transactional(readOnly = true)
    public ListingPage browse(String species, String gender, String petSize, String city, String q,
                              Integer maxAgeMonths, String status, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        AdoptionSpecies sp = parseEnum(AdoptionSpecies.class, species, "species", problems);
        AdoptionGender g = parseEnum(AdoptionGender.class, gender, "gender", problems);
        AdoptionSize sz = parseEnum(AdoptionSize.class, petSize, "petSize", problems);
        AdoptionListingStatus st = parseEnum(AdoptionListingStatus.class, status, "status", problems);
        if (st == AdoptionListingStatus.WITHDRAWN) {
            problems.put("status", "Withdrawn listings are not shown");
        }
        if (maxAgeMonths != null && (maxAgeMonths < 0 || maxAgeMonths > 600)) {
            problems.put("maxAgeMonths", "Max age must be between 0 and 600 months");
        }
        String cityText = VetProfileService.trim(city);
        if (cityText != null && cityText.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String query = VetProfileService.trim(q);
        if (query != null && query.length() > 100) {
            problems.put("q", "Search must be at most 100 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }

        // Every filter the user chose adds one "and" to the SQL WHERE
        AdoptionListingStatus wanted = st == null ? AdoptionListingStatus.AVAILABLE : st;
        Specification<AdoptionListing> where = (root, cq, cb) -> cb.equal(root.get("status"), wanted);
        if (sp != null) {
            where = where.and((root, cq, cb) -> cb.equal(root.get("species"), sp));
        }
        if (g != null) {
            where = where.and((root, cq, cb) -> cb.equal(root.get("gender"), g));
        }
        if (sz != null) {
            where = where.and((root, cq, cb) -> cb.equal(root.get("size"), sz));
        }
        if (maxAgeMonths != null) {
            where = where.and((root, cq, cb) -> cb.lessThanOrEqualTo(root.<Integer>get("ageMonths"), maxAgeMonths));
        }
        if (cityText != null) {
            String like = "%" + VetProfileService.escapeLike(cityText.toLowerCase()) + "%";
            where = where.and((root, cq, cb) -> cb.or(cb.like(cb.lower(root.<String>get("city")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("area")), like, '\\')));
        }
        if (query != null) {
            String like = "%" + VetProfileService.escapeLike(query.toLowerCase()) + "%";
            where = where.and((root, cq, cb) -> cb.or(cb.like(cb.lower(root.<String>get("name")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("breed")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("description")), like, '\\')));
        }
        // MODIFY: a new filter is one more block. Add the @RequestParam in the controller and the parameter above:
        //   if (Boolean.TRUE.equals(vaccinated)) {
        //       where = where.and((root, cq, cb) -> cb.isTrue(root.<Boolean>get("vaccinated")));
        //   }
        // MODIFY: the order of the list is the Sort below, e.g. Sort.Order.asc("name")
        Page<AdoptionListing> found = listings.findAll(where,
                PageRequest.of(p, n, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new ListingPage(found.getContent().stream().map(AdoptionService::toCard).toList(), p, n,
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ListingView get(User user, Long id) {
        AdoptionListing l = listings.findWithPoster(id).orElseThrow(() -> ApiException.notFound(LISTING_NOT_FOUND));
        AdoptionRequest mine = isPoster(l, user) ? null
                : requests.findByListingIdAndRequesterId(l.getId(), user.getId()).orElse(null);
        if (l.getStatus() == AdoptionListingStatus.WITHDRAWN && !isPoster(l, user) && mine == null) {
            throw ApiException.notFound(LISTING_NOT_FOUND);
        }
        return toView(l, user, mine);
    }

    // ---------- poster: create, edit, withdraw, delete ----------

    @Transactional
    public ListingView create(User user, ListingRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        // 1. New row with its poster, 2. check and copy the form, 3. check the limits, 4. save
        AdoptionListing l = new AdoptionListing();
        l.setPoster(user);
        applyFields(user, l, req);
        if (listings.countByPosterAndStatusIn(user, ACTIVE) >= MAX_ACTIVE_LISTINGS) {
            throw new ApiException(HttpStatus.CONFLICT, "You can have at most " + MAX_ACTIVE_LISTINGS
                    + " active listings. Withdraw or close one first.");
        }
        limiter.check(Action.ADOPTION_LISTING, user.getId());
        l.setStatus(AdoptionListingStatus.AVAILABLE);
        return toView(listings.saveAndFlush(l), user, null);
    }

    @Transactional
    public ListingView update(User user, Long id, ListingRequest req) {
        AdoptionListing l = loadForPoster(user, id);
        if (l.getStatus() == AdoptionListingStatus.ADOPTED) {
            throw ApiException.badRequest("An adopted listing can no longer be edited");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        AdoptionListingStatus newStatus = null;
        if (req.status() != null && !req.status().isBlank()) {
            String s = req.status().trim().toUpperCase();
            if (s.equals("AVAILABLE") || s.equals("PENDING")) {
                newStatus = AdoptionListingStatus.valueOf(s);
            } else {
                throw new CareFieldException("status", "Status can only be set to available or on hold");
            }
        }
        applyFields(user, l, req);
        if (newStatus != null && newStatus != l.getStatus()) {
            if (l.getStatus() == AdoptionListingStatus.WITHDRAWN
                    && listings.countByPosterAndStatusIn(user, ACTIVE) >= MAX_ACTIVE_LISTINGS) {
                throw new ApiException(HttpStatus.CONFLICT, "You can have at most " + MAX_ACTIVE_LISTINGS
                        + " active listings. Withdraw or close one first.");
            }
            l.setStatus(newStatus);
        }
        return toView(listings.saveAndFlush(l), user, null);
    }

    @Transactional
    public ListingView withdraw(User user, Long id) {
        AdoptionListing l = loadForPoster(user, id);
        if (l.getStatus() == AdoptionListingStatus.ADOPTED) {
            throw ApiException.badRequest("An adopted listing cannot be withdrawn");
        }
        if (l.getStatus() != AdoptionListingStatus.WITHDRAWN) {
            l.setStatus(AdoptionListingStatus.WITHDRAWN);
            l = listings.saveAndFlush(l);
            declinePending(l, null, "The listing for " + l.getName() + " was withdrawn by the poster.");
        }
        return toView(l, user, null);
    }

    @Transactional
    public void delete(User user, Long id) {
        AdoptionListing l = loadForPoster(user, id);
        List<User> waiting = requests.findForListingAndStatus(l.getId(), AdoptionRequestStatus.PENDING).stream()
                .map(AdoptionRequest::getRequester).toList();
        String name = l.getName();
        listings.delete(l);
        listings.flush();
        for (User u : waiting) {
            notifySafely(() -> notifications.notify(u, NotificationType.ADOPTION_UPDATE, "Adoption listing removed",
                    "The listing for " + name + " was removed by the poster.", "/adoption"));
        }
    }

    @Transactional(readOnly = true)
    public MineResponse mine(User user) {
        List<AdoptionListing> own = listings.findByPosterOrderByCreatedAtDesc(user);
        Map<Long, Long> pending = new HashMap<>();
        if (!own.isEmpty()) {
            for (Object[] row : requests.countByListingsAndStatus(own.stream().map(AdoptionListing::getId).toList(),
                    AdoptionRequestStatus.PENDING)) {
                pending.put((Long) row[0], ((Number) row[1]).longValue());
            }
        }
        List<MyListing> mine = own.stream()
                .map(l -> new MyListing(toCard(l), pending.getOrDefault(l.getId(), 0L)))
                .toList();
        List<RequestView> sent = requests.findSentBy(user).stream().map(r -> toRequestView(r, user)).toList();
        return new MineResponse(mine, sent);
    }

    /** Uploads one listing photo and returns its URL; the form then sends it in photoUrls. */
    public PhotoResponse uploadPhoto(User user, MultipartFile file) {
        // Cheap checks before the limiter, so a wrong file never uses up quota; PhotoStorageService checks again
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload");
        }
        String type = file.getContentType();
        if (type == null || !IMAGE_TYPES.contains(type.toLowerCase())) {
            throw new UploadFieldException(PhotoStorageService.WRONG_TYPE);
        }
        limiter.check(Action.ADOPTION_PHOTO, user.getId());
        return new PhotoResponse(photos.store(file));
    }

    // ---------- requests ----------

    // Checks first (own listing, message length, still open, not asked before), then save and notify the poster
    @Transactional
    public RequestView sendRequest(User user, Long listingId, SendRequest req) {
        AdoptionListing l = listings.findWithPoster(listingId)
                .orElseThrow(() -> ApiException.notFound(LISTING_NOT_FOUND));
        if (l.getStatus() == AdoptionListingStatus.WITHDRAWN) {
            throw ApiException.notFound(LISTING_NOT_FOUND);
        }
        if (isPoster(l, user)) {
            throw ApiException.badRequest("You cannot request to adopt your own listing");
        }
        String message = req == null ? null : VetProfileService.trim(req.message());
        if (message == null || message.length() < 10) {
            throw new CareFieldException("message", "Tell the poster about yourself in at least 10 characters");
        }
        if (message.length() > 500) {
            throw new CareFieldException("message", "Message must be at most 500 characters");
        }
        if (l.getStatus() != AdoptionListingStatus.AVAILABLE) {
            throw ApiException.badRequest("This pet is not open for adoption requests right now");
        }
        if (requests.findByListingIdAndRequesterId(l.getId(), user.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already sent a request for this pet");
        }
        if (requests.countByRequesterAndStatus(user, AdoptionRequestStatus.PENDING) >= MAX_PENDING_REQUESTS) {
            throw ApiException.badRequest("You can have at most " + MAX_PENDING_REQUESTS
                    + " pending adoption requests. Cancel one or wait for an answer first.");
        }
        limiter.check(Action.ADOPTION_REQUEST, user.getId());

        AdoptionRequest r = new AdoptionRequest();
        r.setListing(l);
        r.setRequester(user);
        r.setMessage(message);
        r.setStatus(AdoptionRequestStatus.PENDING);
        try {
            r = requests.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already sent a request for this pet");
        }
        User poster = l.getPoster();
        String body = VetProfileService.firstName(user.getFullName()) + " would like to adopt " + l.getName() + ": "
                + NotificationCenter.clip(message, 160);
        Long lid = l.getId();
        notifySafely(() -> notifications.notify(poster, NotificationType.ADOPTION_REQUEST, "New adoption request",
                body, link(lid)));
        return toRequestView(r, user);
    }

    @Transactional(readOnly = true)
    public List<RequestView> listRequests(User user, Long listingId) {
        AdoptionListing l = loadForPoster(user, listingId);
        return requests.findForListing(l.getId()).stream().map(r -> toRequestView(r, user)).toList();
    }

    // Request ACCEPTED, listing ADOPTED, the other waiting requests DECLINED, and everyone is told
    @Transactional
    public RequestView accept(User user, Long requestId) {
        AdoptionRequest r = loadRequestForPoster(user, requestId);
        AdoptionListing l = r.getListing();
        if (r.getStatus() != AdoptionRequestStatus.PENDING) {
            throw ApiException.badRequest("Only a pending request can be accepted");
        }
        if (!ACTIVE.contains(l.getStatus())) {
            throw ApiException.badRequest("This listing is no longer open");
        }
        r.setStatus(AdoptionRequestStatus.ACCEPTED);
        r = requests.saveAndFlush(r);
        l.setStatus(AdoptionListingStatus.ADOPTED);
        listings.saveAndFlush(l);
        User adopter = r.getRequester();
        String name = l.getName();
        Long lid = l.getId();
        notifySafely(() -> notifications.notify(adopter, NotificationType.ADOPTION_UPDATE,
                "Adoption request accepted", "Your request to adopt " + name
                        + " was accepted. Open the listing to see the poster's phone number.", link(lid)));
        declinePending(l, r.getId(), "Your request to adopt " + name + " was declined: another adopter was chosen.");
        return toRequestView(r, user);
    }

    @Transactional
    public RequestView decline(User user, Long requestId) {
        AdoptionRequest r = loadRequestForPoster(user, requestId);
        if (r.getStatus() != AdoptionRequestStatus.PENDING) {
            throw ApiException.badRequest("Only a pending request can be declined");
        }
        r.setStatus(AdoptionRequestStatus.DECLINED);
        r = requests.saveAndFlush(r);
        User requester = r.getRequester();
        String name = r.getListing().getName();
        Long lid = r.getListing().getId();
        notifySafely(() -> notifications.notify(requester, NotificationType.ADOPTION_UPDATE,
                "Adoption request declined", "Your request to adopt " + name + " was declined.", link(lid)));
        return toRequestView(r, user);
    }

    @Transactional
    public RequestView cancel(User user, Long requestId) {
        AdoptionRequest r = requests.findDetail(requestId)
                .orElseThrow(() -> ApiException.notFound(REQUEST_NOT_FOUND));
        if (!r.getRequester().getId().equals(user.getId())) {
            throw ApiException.notFound(REQUEST_NOT_FOUND);
        }
        if (r.getStatus() != AdoptionRequestStatus.PENDING) {
            throw ApiException.badRequest("Only a pending request can be cancelled");
        }
        r.setStatus(AdoptionRequestStatus.CANCELLED);
        r = requests.saveAndFlush(r);
        User poster = r.getListing().getPoster();
        String body = VetProfileService.firstName(user.getFullName()) + " cancelled their request to adopt "
                + r.getListing().getName() + ".";
        Long lid = r.getListing().getId();
        notifySafely(() -> notifications.notify(poster, NotificationType.ADOPTION_UPDATE,
                "Adoption request cancelled", body, link(lid)));
        return toRequestView(r, user);
    }

    // ---------- helpers ----------

    /** Validates every field of the form and copies it onto the listing; field errors are reported together. */
    private void applyFields(User user, AdoptionListing l, ListingRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        String name = VetProfileService.trim(req.name());
        if (name == null) {
            problems.put("name", "Name is required");
        } else if (name.length() > 60) {
            problems.put("name", "Name must be at most 60 characters");
        }
        AdoptionSpecies species = parseEnum(AdoptionSpecies.class, req.species(), "species", problems);
        if (species == null && !problems.containsKey("species")) {
            problems.put("species", "Please choose a species");
        }
        String breed = VetProfileService.trim(req.breed());
        if (breed != null && breed.length() > 60) {
            problems.put("breed", "Breed must be at most 60 characters");
        }
        if (req.ageMonths() != null && (req.ageMonths() < 0 || req.ageMonths() > 600)) {
            problems.put("ageMonths", "Age must be between 0 and 600 months");
        }
        AdoptionGender gender = parseEnum(AdoptionGender.class, req.gender(), "gender", problems);
        AdoptionSize size = parseEnum(AdoptionSize.class, req.size(), "size", problems);
        String description = VetProfileService.trim(req.description());
        if (description == null || description.length() < 20) {
            problems.put("description", "Describe the pet in at least 20 characters");
        } else if (description.length() > 2000) {
            problems.put("description", "Description must be at most 2000 characters");
        }
        String city = VetProfileService.trim(req.city());
        if (city == null) {
            problems.put("city", "City is required");
        } else if (city.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String area = VetProfileService.trim(req.area());
        if (area != null && area.length() > 120) {
            problems.put("area", "Area must be at most 120 characters");
        }
        String reason = VetProfileService.trim(req.reason());
        if (reason != null && reason.length() > 300) {
            problems.put("reason", "Reason must be at most 300 characters");
        }
        // MODIFY: validation of a new field. The key ("color") is the input name in AdoptionForm.js:
        //   String color = VetProfileService.trim(req.color());
        //   if (color != null && color.length() > 40) {
        //       problems.put("color", "Colour must be at most 40 characters");
        //   }
        List<String> photoUrls = new ArrayList<>();
        if (req.photoUrls() != null) {
            for (String u : req.photoUrls()) {
                String url = VetProfileService.trim(u);
                if (url == null) {
                    continue;
                }
                if (url.length() > 600 || !isUploadedImageUrl(url) || url.contains("\n")) {
                    problems.put("photoUrls", "Add photos through the upload button");
                    break;
                }
                photoUrls.add(url);
            }
            if (photoUrls.size() > AdoptionListing.MAX_PHOTOS) {
                problems.put("photoUrls", "Add at most " + AdoptionListing.MAX_PHOTOS + " photos");
            }
        }
        if (req.petId() != null && pets.findByIdAndOwner(req.petId(), user).isEmpty()) {
            problems.put("petId", "Pet not found among your pets");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        // Everything is fine: request DTO -> entity. MODIFY: add  l.setColor(color);
        l.setPetId(req.petId());
        l.setName(name);
        l.setSpecies(species);
        l.setBreed(breed);
        l.setAgeMonths(req.ageMonths());
        l.setGender(gender == null ? AdoptionGender.UNKNOWN : gender);
        l.setSize(size);
        l.setVaccinated(Boolean.TRUE.equals(req.vaccinated()));
        l.setNeutered(Boolean.TRUE.equals(req.neutered()));
        l.setDescription(description);
        l.setCity(city);
        l.setArea(area);
        l.setReason(reason);
        l.replacePhotos(photoUrls);
    }

    /** Declines every PENDING request on the listing except keepId, and tells each requester. */
    private void declinePending(AdoptionListing l, Long keepId, String message) {
        Long lid = l.getId();
        for (AdoptionRequest other : requests.findForListingAndStatus(lid, AdoptionRequestStatus.PENDING)) {
            if (other.getId().equals(keepId)) {
                continue;
            }
            other.setStatus(AdoptionRequestStatus.DECLINED);
            requests.save(other);
            User u = other.getRequester();
            notifySafely(() -> notifications.notify(u, NotificationType.ADOPTION_UPDATE, "Adoption request declined",
                    message, link(lid)));
        }
        requests.flush();
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    private AdoptionListing loadForPoster(User user, Long id) {
        AdoptionListing l = listings.findWithPoster(id).orElseThrow(() -> ApiException.notFound(LISTING_NOT_FOUND));
        if (!isPoster(l, user)) {
            throw ApiException.notFound(LISTING_NOT_FOUND);
        }
        return l;
    }

    // ===== IMPORTANT: ownership check, only the person who listed the pet may answer =====
    private AdoptionRequest loadRequestForPoster(User user, Long requestId) {
        AdoptionRequest r = requests.findDetail(requestId)
                .orElseThrow(() -> ApiException.notFound(REQUEST_NOT_FOUND));
        if (!isPoster(r.getListing(), user)) {
            throw ApiException.notFound(REQUEST_NOT_FOUND);
        }
        return r;
    }

    private static boolean isPoster(AdoptionListing l, User user) {
        return l.getPoster().getId().equals(user.getId());
    }

    /** Only URLs our own upload can produce: https (Cloudinary) or the backend's local /uploads fallback. */
    private boolean isUploadedImageUrl(String url) {
        return url.toLowerCase().startsWith("https://") || PublicLinks.isOwnUpload(props, url);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String field,
                                                   Map<String, String> problems) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            problems.put(field, "Unknown " + field + " value");
            return null;
        }
    }

    // MODIFY: a new business method uses loadForPoster to check the owner, for example:
    //   @Transactional(readOnly = true)
    //   public long requestCount(User user, Long id) {
    //       return requests.countByListingId(loadForPoster(user, id).getId());
    //   }

    // Entity -> response DTO. MODIFY: pass l.getColor() in the same position as in ListingView.
    private ListingView toView(AdoptionListing l, User viewer, AdoptionRequest mine) {
        boolean poster = isPoster(l, viewer);
        boolean phoneAllowed = poster || (mine != null && mine.getStatus() == AdoptionRequestStatus.ACCEPTED);
        long pendingCount = 0;
        if (poster) {
            pendingCount = requests.findForListingAndStatus(l.getId(), AdoptionRequestStatus.PENDING).size();
        }
        User p = l.getPoster();
        return new ListingView(l.getId(), p.getId(), p.getFullName(), phoneAllowed ? p.getPhone() : null, poster,
                poster ? l.getPetId() : null, l.getName(), l.getSpecies().name(), l.getBreed(), l.getAgeMonths(),
                l.getGender() == null ? null : l.getGender().name(), l.getSize() == null ? null : l.getSize().name(),
                l.isVaccinated(), l.isNeutered(), l.getDescription(), l.getCity(), l.getArea(), l.getReason(),
                UploadUrls.current(l.photoList()), l.getStatus().name(), l.getCreatedAt(), l.getUpdatedAt(),
                mine == null ? null : toRequestView(mine, viewer), pendingCount);
    }

    static ListingCard toCard(AdoptionListing l) {
        List<String> photos = UploadUrls.current(l.photoList());
        return new ListingCard(l.getId(), l.getName(), l.getSpecies().name(), l.getBreed(), l.getAgeMonths(),
                l.getGender() == null ? null : l.getGender().name(), l.getSize() == null ? null : l.getSize().name(),
                l.getCity(), l.getArea(), l.getStatus().name(), photos.isEmpty() ? null : photos.get(0),
                l.getCreatedAt());
    }

    /** Request rows never carry a phone or email; the requester's name is shown in full to the poster. */
    private static RequestView toRequestView(AdoptionRequest r, User viewer) {
        AdoptionListing l = r.getListing();
        return new RequestView(r.getId(), l.getId(), l.getName(), r.getRequester().getId(),
                r.getRequester().getFullName(), r.getMessage(), r.getStatus().name(), r.getCreatedAt(),
                r.getUpdatedAt());
    }

    private static String link(Long listingId) {
        return "/adoption/" + listingId;
    }

    private static void notifySafely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Adoption notification failed: {}", e.getMessage());
        }
    }
}
