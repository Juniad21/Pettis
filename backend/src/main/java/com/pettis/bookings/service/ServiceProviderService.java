// The service directory and provider profiles.
// Feature: Services and Bookings.
package com.pettis.bookings.service;

import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.bookings.dto.ServiceDtos.*;
import com.pettis.bookings.model.BookingStatus;
import com.pettis.bookings.model.ProviderType;
import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.bookings.repository.BookingRepository;
import com.pettis.bookings.repository.ProviderReviewRepository;
import com.pettis.bookings.repository.ServiceOfferingRepository;
import com.pettis.bookings.repository.ServiceProviderRepository;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.UploadFieldException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.ratelimit.ServiceRateLimiter;
import com.pettis.common.ratelimit.ServiceRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.nearby.service.NearbyPlaceService;
import com.pettis.televet.service.VetProfileService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Service discovery (vet clinics, groomers, trainers), public provider pages, and a provider's own profile and
 * offerings (Module 3, Zarif). The directory never returns an email. Role checks happen here, not in SecurityConfig.
 */
@Service
public class ServiceProviderService {

    public static final String PROVIDERS_ONLY = "Provider accounts only";
    public static final String PROVIDER_NOT_FOUND = "Provider not found";
    public static final String OFFERING_NOT_FOUND = "Service not found";
    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 50;
    public static final int MAX_OFFERINGS = 20;
    public static final int MAX_DISTANCE_SCAN = 2000;
    public static final BigDecimal MAX_PRICE = new BigDecimal("1000000");
    /** TRANSPORT providers are not in the directory; they work from the transport board. */
    public static final Set<ProviderType> DISCOVERABLE = EnumSet.of(ProviderType.VET_CLINIC, ProviderType.GROOMING,
            ProviderType.TRAINING);
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final ServiceProviderRepository providers;
    private final ServiceOfferingRepository offerings;
    private final ProviderReviewRepository reviews;
    private final BookingRepository bookings;
    private final PhotoStorageService photos;
    private final ServiceRateLimiter limiter;

    public ServiceProviderService(ServiceProviderRepository providers, ServiceOfferingRepository offerings,
                                  ProviderReviewRepository reviews, BookingRepository bookings,
                                  PhotoStorageService photos, ServiceRateLimiter limiter) {
        this.providers = providers;
        this.offerings = offerings;
        this.reviews = reviews;
        this.bookings = bookings;
        this.photos = photos;
        this.limiter = limiter;
    }

    // ---------- directory ----------

    @Transactional(readOnly = true)
    public ProviderPage directory(String type, String city, String q, Double maxDistanceKm, Double lat, Double lng,
                                  String sort, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        ProviderType pt = null;
        if (type != null && !type.isBlank() && !type.equalsIgnoreCase("ALL")) {
            try {
                pt = ProviderType.valueOf(type.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("type", "Type must be VET_CLINIC, GROOMING or TRAINING");
            }
            if (pt != null && !DISCOVERABLE.contains(pt)) {
                problems.put("type", "Type must be VET_CLINIC, GROOMING or TRAINING");
            }
        }
        String c = city == null ? "" : city.trim();
        if (c.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String query = q == null ? "" : q.trim();
        if (query.length() > 100) {
            problems.put("q", "Search must be at most 100 characters");
        }
        boolean hasPoint = lat != null && lng != null;
        if ((lat == null) != (lng == null)) {
            problems.put(lat == null ? "lat" : "lng", "Send both lat and lng");
        }
        if (lat != null && (lat < -90 || lat > 90)) {
            problems.put("lat", "Latitude must be between -90 and 90");
        }
        if (lng != null && (lng < -180 || lng > 180)) {
            problems.put("lng", "Longitude must be between -180 and 180");
        }
        if (maxDistanceKm != null) {
            if (maxDistanceKm < 0.1 || maxDistanceKm > 500) {
                problems.put("maxDistanceKm", "Distance must be between 0.1 and 500 km");
            } else if (!hasPoint) {
                problems.put("maxDistanceKm", "Share your location to filter by distance");
            }
        }
        String s = sort == null || sort.isBlank() ? "rating" : sort.trim().toLowerCase(Locale.ROOT);
        if (!s.equals("rating") && !s.equals("distance") && !s.equals("name")) {
            problems.put("sort", "Sort must be rating, distance or name");
        } else if (s.equals("distance") && !hasPoint) {
            problems.put("sort", "Share your location to sort by distance");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }

        ProviderType onlyType = pt;
        Specification<ServiceProvider> where = (root, cq, cb) -> cb.isTrue(root.<Boolean>get("active"));
        where = where.and(onlyType != null
                ? (root, cq, cb) -> cb.equal(root.get("type"), onlyType)
                : (root, cq, cb) -> root.get("type").in(DISCOVERABLE));
        if (!c.isEmpty()) {
            String like = "%" + VetProfileService.escapeLike(c.toLowerCase(Locale.ROOT)) + "%";
            where = where.and((root, cq, cb) -> cb.like(cb.lower(root.<String>get("city")), like, '\\'));
        }
        if (!query.isEmpty()) {
            String like = "%" + VetProfileService.escapeLike(query.toLowerCase(Locale.ROOT)) + "%";
            where = where.and((root, cq, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("businessName")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("description")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("area")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("city")), like, '\\')));
        }

        if (hasPoint && (s.equals("distance") || maxDistanceKm != null)) {
            return byDistance(where, lat, lng, maxDistanceKm, s, p, n);
        }
        Sort order = s.equals("name")
                ? Sort.by(Sort.Order.asc("businessName").ignoreCase(), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("averageRating"), Sort.Order.desc("ratingCount"), Sort.Order.asc("id"));
        Page<ServiceProvider> found = providers.findAll(where, PageRequest.of(p, n, order));
        List<ServiceProvider> content = found.getContent();
        Map<Long, BigDecimal> prices = minPrices(content);
        List<ProviderCard> items = content.stream()
                .map(sp -> toCard(sp, prices.get(sp.getId()), hasPoint ? distance(sp, lat, lng) : null))
                .toList();
        return new ProviderPage(items, p, n, found.getTotalElements(), found.getTotalPages());
    }

    /** Distance needs every match in memory: filter by radius, sort, then cut the page. */
    private ProviderPage byDistance(Specification<ServiceProvider> where, double lat, double lng, Double maxKm,
                                    String sort, int p, int n) {
        Sort base = Sort.by(Sort.Order.desc("averageRating"), Sort.Order.desc("ratingCount"), Sort.Order.asc("id"));
        List<ServiceProvider> all = providers.findAll(where, PageRequest.of(0, MAX_DISTANCE_SCAN, base)).getContent();
        record Hit(ServiceProvider sp, Double km) {}
        List<Hit> hits = new ArrayList<>();
        for (ServiceProvider sp : all) {
            Double km = distance(sp, lat, lng);
            if (maxKm != null && (km == null || km > maxKm)) {
                continue;
            }
            hits.add(new Hit(sp, km));
        }
        if (sort.equals("distance")) {
            hits.sort(Comparator.comparing(Hit::km, Comparator.nullsLast(Comparator.naturalOrder())));
        } else if (sort.equals("name")) {
            hits.sort(Comparator.comparing(h -> h.sp().getBusinessName(), String.CASE_INSENSITIVE_ORDER));
        }
        int total = hits.size();
        int from = Math.min(p * n, total);
        int to = Math.min(from + n, total);
        List<Hit> slice = hits.subList(from, to);
        Map<Long, BigDecimal> prices = minPrices(slice.stream().map(Hit::sp).toList());
        List<ProviderCard> items = slice.stream()
                .map(h -> toCard(h.sp(), prices.get(h.sp().getId()), h.km()))
                .toList();
        return new ProviderPage(items, p, n, total, (total + n - 1) / n);
    }

    @Transactional(readOnly = true)
    public ProviderDetail detail(Long id) {
        ServiceProvider sp = providers.findById(id).orElseThrow(() -> ApiException.notFound(PROVIDER_NOT_FOUND));
        if (!DISCOVERABLE.contains(sp.getType())) {
            throw ApiException.notFound(PROVIDER_NOT_FOUND);
        }
        List<OfferingView> active = offerings.findByProviderAndActiveTrueOrderByNameAsc(sp).stream()
                .map(ServiceProviderService::toOffering)
                .toList();
        List<ReviewView> recent = reviews.findRecentForProvider(sp.getId(), PageRequest.of(0, 5)).stream()
                .map(r -> new ReviewView(r.getStars(), r.getComment(),
                        VetProfileService.firstName(r.getOwner().getFullName()), r.getCreatedAt()))
                .toList();
        return new ProviderDetail(sp.getId(), sp.getBusinessName(), sp.getType().name(), sp.getDescription(),
                sp.getCity(), sp.getArea(), sp.getAddress(), sp.getLatitude(), sp.getLongitude(), sp.getPhone(),
                UploadUrls.current(sp.getPhotoUrl()), sp.getOpeningHours(), sp.isActive(), VetProfileService.round1(sp.getAverageRating()),
                sp.getRatingCount(), active, recent);
    }

    // ---------- own profile ----------

    @Transactional(readOnly = true)
    public ProviderProfileView myProfile(User user) {
        return toOwnView(requireProvider(user));
    }

    @Transactional
    public ProviderProfileView update(User user, ProviderProfileRequest req) {
        ServiceProvider sp = requireProvider(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String name = VetProfileService.trim(req.businessName());
        if (name == null) {
            problems.put("businessName", "Business name is required");
        } else if (name.length() < 2 || name.length() > 120) {
            problems.put("businessName", "Business name must be 2 to 120 characters");
        }
        String description = VetProfileService.trim(req.description());
        if (description != null && description.length() > 1000) {
            problems.put("description", "Description must be at most 1000 characters");
        }
        String c = VetProfileService.trim(req.city());
        if (c == null) {
            problems.put("city", "City is required");
        } else if (c.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String area = VetProfileService.trim(req.area());
        if (area != null && area.length() > 80) {
            problems.put("area", "Area must be at most 80 characters");
        }
        String address = VetProfileService.trim(req.address());
        if (address != null && address.length() > 250) {
            problems.put("address", "Address must be at most 250 characters");
        }
        checkPoint(req.latitude(), req.longitude(), "latitude", "longitude", problems);
        String phone = VetProfileService.trim(req.phone());
        if (phone != null && phone.length() > 30) {
            problems.put("phone", "Phone must be at most 30 characters");
        }
        String hours = VetProfileService.trim(req.openingHours());
        if (hours != null && hours.length() > 120) {
            problems.put("openingHours", "Opening hours must be at most 120 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        sp.setBusinessName(name);
        sp.setDescription(description);
        sp.setCity(c);
        sp.setArea(area);
        sp.setAddress(address);
        sp.setLatitude(req.latitude());
        sp.setLongitude(req.longitude());
        sp.setPhone(phone);
        sp.setOpeningHours(hours);
        if (req.active() != null) {
            sp.setActive(req.active());
        }
        return toOwnView(providers.saveAndFlush(sp));
    }

    /** Uploads the business photo. No transaction: the upload can take a while. */
    public ProviderProfileView uploadPhoto(User user, MultipartFile file) {
        ServiceProvider sp = requireProvider(user);
        // Cheap checks before the limiter, so a wrong file never uses up quota; PhotoStorageService checks again
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload");
        }
        String type = file.getContentType();
        if (type == null || !IMAGE_TYPES.contains(type.toLowerCase(Locale.ROOT))) {
            throw new UploadFieldException(PhotoStorageService.WRONG_TYPE);
        }
        limiter.check(Action.PROVIDER_PHOTO, user.getId());
        String url = photos.store(file);
        sp.setPhotoUrl(url);
        return toOwnView(providers.saveAndFlush(sp));
    }

    // ---------- own offerings ----------

    @Transactional(readOnly = true)
    public List<OfferingView> myOfferings(User user) {
        ServiceProvider sp = requireProvider(user);
        return offerings.findByProviderOrderByCreatedAtAsc(sp).stream().map(ServiceProviderService::toOffering)
                .toList();
    }

    @Transactional
    public OfferingView createOffering(User user, OfferingRequest req) {
        ServiceProvider sp = requireProvider(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = checkOffering(req);
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        boolean active = req.active() == null || req.active();
        if (active && offerings.countByProviderAndActiveTrue(sp) >= MAX_OFFERINGS) {
            throw new ApiException(HttpStatus.CONFLICT, "You can list at most " + MAX_OFFERINGS
                    + " active services. Remove or deactivate one first.");
        }
        ServiceOffering o = new ServiceOffering();
        o.setProvider(sp);
        apply(o, req);
        o.setActive(active);
        return toOffering(offerings.saveAndFlush(o));
    }

    @Transactional
    public OfferingView updateOffering(User user, Long id, OfferingRequest req) {
        ServiceProvider sp = requireProvider(user);
        ServiceOffering o = offerings.findByIdAndProvider(id, sp)
                .orElseThrow(() -> ApiException.notFound(OFFERING_NOT_FOUND));
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = checkOffering(req);
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        boolean active = req.active() == null ? o.isActive() : req.active();
        if (active && !o.isActive() && offerings.countByProviderAndActiveTrue(sp) >= MAX_OFFERINGS) {
            throw new ApiException(HttpStatus.CONFLICT, "You can list at most " + MAX_OFFERINGS
                    + " active services. Deactivate another one first.");
        }
        apply(o, req);
        o.setActive(active);
        return toOffering(offerings.saveAndFlush(o));
    }

    /** Deletes the offering, or only deactivates it when bookings reference it (they keep showing its name). */
    @Transactional
    public OfferingDeleteResult deleteOffering(User user, Long id) {
        ServiceProvider sp = requireProvider(user);
        ServiceOffering o = offerings.findByIdAndProvider(id, sp)
                .orElseThrow(() -> ApiException.notFound(OFFERING_NOT_FOUND));
        if (bookings.existsByOffering(o)) {
            o.setActive(false);
            offerings.saveAndFlush(o);
            return new OfferingDeleteResult(o.getId(), false, true);
        }
        offerings.delete(o);
        offerings.flush();
        return new OfferingDeleteResult(id, true, false);
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: role check, only provider accounts =====
    /** PROVIDER accounts only (403), then the caller's own ServiceProvider (404 if it is somehow missing). */
    public ServiceProvider requireProvider(User user) {
        if (user.getRole() != AccountRole.PROVIDER) {
            throw new ApiException(HttpStatus.FORBIDDEN, PROVIDERS_ONLY);
        }
        return providers.findByUser(user).orElseThrow(() -> ApiException.notFound("Provider profile not found"));
    }

    private static Map<String, String> checkOffering(OfferingRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        String name = VetProfileService.trim(req.name());
        if (name == null || name.length() < 3 || name.length() > 80) {
            problems.put("name", "Name must be 3 to 80 characters");
        }
        String description = VetProfileService.trim(req.description());
        if (description != null && description.length() > 500) {
            problems.put("description", "Description must be at most 500 characters");
        }
        BigDecimal price = req.price();
        if (price != null && (price.signum() < 0 || price.compareTo(MAX_PRICE) > 0 || price.scale() > 2)) {
            problems.put("price", "Price must be between 0 and 1,000,000 with at most 2 decimals");
        }
        if (req.durationMinutes() == null) {
            problems.put("durationMinutes", "Duration is required");
        } else if (req.durationMinutes() < 15 || req.durationMinutes() > 480) {
            problems.put("durationMinutes", "Duration must be between 15 and 480 minutes");
        }
        return problems;
    }

    private static void apply(ServiceOffering o, OfferingRequest req) {
        o.setName(VetProfileService.trim(req.name()));
        o.setDescription(VetProfileService.trim(req.description()));
        o.setPrice(req.price());
        o.setDurationMinutes(req.durationMinutes());
    }

    /** Both or neither, each in range. */
    public static void checkPoint(Double lat, Double lng, String latField, String lngField, Map<String, String> problems) {
        if ((lat == null) != (lng == null)) {
            problems.put(lat == null ? latField : lngField, "Send both latitude and longitude, or neither");
            return;
        }
        if (lat != null && (lat < -90 || lat > 90)) {
            problems.put(latField, "Latitude must be between -90 and 90");
        }
        if (lng != null && (lng < -180 || lng > 180)) {
            problems.put(lngField, "Longitude must be between -180 and 180");
        }
    }

    private Map<Long, BigDecimal> minPrices(List<ServiceProvider> list) {
        Map<Long, BigDecimal> out = new HashMap<>();
        if (list.isEmpty()) {
            return out;
        }
        for (Object[] row : offerings.minPrices(list.stream().map(ServiceProvider::getId).toList())) {
            out.put((Long) row[0], (BigDecimal) row[1]);
        }
        return out;
    }

    private static Double distance(ServiceProvider sp, double lat, double lng) {
        if (sp.getLatitude() == null || sp.getLongitude() == null) {
            return null;
        }
        double km = NearbyPlaceService.haversineKm(lat, lng, sp.getLatitude(), sp.getLongitude());
        return Math.round(km * 10) / 10.0;
    }

    private static ProviderCard toCard(ServiceProvider sp, BigDecimal fromPrice, Double km) {
        return new ProviderCard(sp.getId(), sp.getBusinessName(), sp.getType().name(), sp.getCity(), sp.getArea(),
                UploadUrls.current(sp.getPhotoUrl()), sp.getOpeningHours(), VetProfileService.round1(sp.getAverageRating()),
                sp.getRatingCount(), fromPrice, km);
    }

    static OfferingView toOffering(ServiceOffering o) {
        return new OfferingView(o.getId(), o.getName(), o.getDescription(), o.getPrice(), o.getDurationMinutes(),
                o.isActive());
    }

    private ProviderProfileView toOwnView(ServiceProvider sp) {
        return new ProviderProfileView(sp.getId(), sp.getType().name(), sp.getBusinessName(), sp.getDescription(),
                sp.getCity(), sp.getArea(), sp.getAddress(), sp.getLatitude(), sp.getLongitude(), sp.getPhone(),
                UploadUrls.current(sp.getPhotoUrl()), sp.getOpeningHours(), sp.isActive(), VetProfileService.round1(sp.getAverageRating()),
                sp.getRatingCount(), bookings.countByProviderAndStatus(sp, BookingStatus.REQUESTED),
                bookings.countByProviderAndStatus(sp, BookingStatus.CONFIRMED),
                offerings.countByProviderAndActiveTrue(sp));
    }
}
