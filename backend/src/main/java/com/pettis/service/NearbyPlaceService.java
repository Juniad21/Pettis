package com.pettis.service;

import com.pettis.config.AppProperties;
import com.pettis.config.NearbyProperties;
import com.pettis.dto.NearbyDtos;
import com.pettis.dto.NearbyDtos.*;
import com.pettis.exception.ApiException;
import com.pettis.exception.NearbyFieldException;
import com.pettis.model.NearbyCategory;
import com.pettis.model.NearbySamplePlace;
import com.pettis.model.NearbySavedPlace;
import com.pettis.model.User;
import com.pettis.repository.NearbySamplePlaceRepository;
import com.pettis.repository.NearbySavedPlaceRepository;
import com.pettis.service.GooglePlacesService.PlacesException;
import com.pettis.service.OverpassService.OverpassException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nearby Services Map (Module 2, Anik). Provider order for a search:
 * <ol>
 *   <li>Google Places, when the server key is set and the call works (source GOOGLE);</li>
 *   <li>otherwise OpenStreetMap through the free Overpass API, when enabled and the call works (OPENSTREETMAP);</li>
 *   <li>otherwise the fictional sample directory (SAMPLE).</li>
 * </ol>
 * The response says which source answered and carries a notice for OpenStreetMap and sample data. A provider
 * problem never becomes a 500. Favorites store only the place id, a name and the category.
 */
@Service
public class NearbyPlaceService {

    public static final String SAMPLE_PREFIX = "sample-";
    public static final int MAX_FAVORITES = 100;
    public static final int MAX_QUERY_LENGTH = 100;
    public static final List<String> SORTS = List.of("distance", "rating", "name");

    /** Values of NearbySearchResponse.source. */
    public static final String SOURCE_GOOGLE = "GOOGLE";
    public static final String SOURCE_OSM = "OPENSTREETMAP";
    public static final String SOURCE_SAMPLE = "SAMPLE";

    static final String NOTICE_NO_KEY =
            "Showing sample data: live place data is not set up on this server (no Google Places key).";
    static final String NOTICE_NO_RATINGS =
            " Sample places have no ratings, so the minimum rating filter hides them.";
    static final String NOTICE_OSM =
            "Showing real places from OpenStreetMap (community data, may be incomplete, no ratings)";
    static final String NOTICE_OSM_NO_RATING_FILTER =
            " The minimum rating filter is not applied because OpenStreetMap has no ratings.";
    static final String NOTICE_OSM_NO_OPEN_NOW =
            " Opening status is not known for OpenStreetMap places, so \"Open now\" hides them.";
    static final String NOTICE_OSM_NO_HOSPITALS =
            " OpenStreetMap has no separate tag for pet hospitals: try \"Vet clinics\".";

    private static final Pattern HOURS = Pattern.compile("(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})");

    private final NearbyProperties props;
    private final GooglePlacesService google;
    private final OverpassService overpass;
    private final NearbySamplePlaceRepository samples;
    private final NearbySavedPlaceRepository saved;
    private final ZoneId zone;
    private final Supplier<Instant> clock;

    @Autowired
    public NearbyPlaceService(NearbyProperties props, GooglePlacesService google, OverpassService overpass,
                              NearbySamplePlaceRepository samples, NearbySavedPlaceRepository saved, AppProperties app) {
        this(props, google, overpass, samples, saved, ZoneId.of(app.timezone()), Instant::now);
    }

    /** For tests: fixed timezone and clock (used for the sample "open now" flag). */
    public NearbyPlaceService(NearbyProperties props, GooglePlacesService google, OverpassService overpass,
                              NearbySamplePlaceRepository samples, NearbySavedPlaceRepository saved, ZoneId zone,
                              Supplier<Instant> clock) {
        this.props = props;
        this.google = google;
        this.overpass = overpass;
        this.samples = samples;
        this.saved = saved;
        this.zone = zone;
        this.clock = clock;
    }

    public NearbyStatusResponse status() {
        List<NearbyCategoryOption> categories = Arrays.stream(NearbyCategory.values())
                .map(c -> new NearbyCategoryOption(c.name(), c.getLabel()))
                .toList();
        return new NearbyStatusResponse(google.isConfigured(), props.effectiveDefaultRadiusKm(), props.getMaxRadiusKm(),
                categories);
    }

    // ---------- Search ----------

    /**
     * Validates, then searches Google (when configured), else OpenStreetMap (when enabled), else the sample
     * directory. Never throws for a provider problem.
     */
    public NearbySearchResponse search(Double lat, Double lng, Double radiusKm, String category, String q,
                                       Boolean openNow, Double minRating, String sort) {
        Map<String, String> errors = new LinkedHashMap<>();
        validateCoordinates(lat, lng, errors);
        double radius = radiusKm == null ? props.effectiveDefaultRadiusKm() : radiusKm;
        if (Double.isNaN(radius) || radius < 1 || radius > props.getMaxRadiusKm()) {
            errors.put("radiusKm", "Radius must be between 1 and " + props.getMaxRadiusKm() + " km");
        }
        NearbyCategory cat = null;
        try {
            cat = parseCategory(category);
        } catch (IllegalArgumentException e) {
            errors.put("category", "Unknown category");
        }
        String query = q == null ? "" : q.trim();
        if (query.length() > MAX_QUERY_LENGTH) {
            errors.put("q", "Search text must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        double min = minRating == null ? 0 : minRating;
        if (Double.isNaN(min) || min < 0 || min > 5) {
            errors.put("minRating", "Minimum rating must be between 0 and 5");
        }
        String sortKey = sort == null || sort.isBlank() ? "distance" : sort.trim().toLowerCase(Locale.ROOT);
        if (!SORTS.contains(sortKey)) {
            errors.put("sort", "Sort must be distance, rating or name");
        }
        if (!errors.isEmpty()) {
            throw new NearbyFieldException(errors);
        }

        List<NearbyPlaceItem> raw = null;
        String source = null;
        String notice = null;
        String googleProblem = null;
        if (google.isConfigured()) {
            try {
                raw = google.search(lat, lng, radius, cat, query);
                source = SOURCE_GOOGLE;
            } catch (PlacesException e) {
                googleProblem = e.getMessage();
            }
        }
        String osmProblem = null;
        if (raw == null && overpass.isEnabled()) {
            try {
                raw = textFilter(overpass.search(lat, lng, radius, cat), query);
                source = SOURCE_OSM;
                notice = NOTICE_OSM + ".";
                if (googleProblem != null) {
                    notice += " Google Places was unavailable (" + googleProblem + ").";
                }
                if (min > 0) {
                    notice += NOTICE_OSM_NO_RATING_FILTER;
                }
                if (Boolean.TRUE.equals(openNow)) {
                    notice += NOTICE_OSM_NO_OPEN_NOW;
                }
                if (cat == NearbyCategory.PET_HOSPITAL) {
                    notice += NOTICE_OSM_NO_HOSPITALS;
                }
            } catch (OverpassException e) {
                osmProblem = e.getMessage();
            }
        }
        if (raw == null) {
            raw = sampleSearch(cat, query);
            source = SOURCE_SAMPLE;
            if (googleProblem != null) {
                notice = "Live data unavailable (" + googleProblem
                        + (osmProblem == null ? "" : "; " + osmProblem) + "), showing sample data.";
            } else if (osmProblem != null) {
                notice = "Live data unavailable (" + osmProblem + "), showing sample data.";
            } else {
                notice = NOTICE_NO_KEY;
            }
            if (min > 0) {
                notice = notice + NOTICE_NO_RATINGS;
            }
        }

        // OpenStreetMap has no ratings: the minimum rating filter is skipped instead of hiding every place
        double ratingFilter = SOURCE_OSM.equals(source) ? 0 : min;
        List<NearbyPlaceItem> places = filterAndSort(raw, lat, lng, radius, Boolean.TRUE.equals(openNow), ratingFilter,
                sortKey);
        return new NearbySearchResponse(places, source, notice, google.isConfigured(), lat, lng, radius, cat, sortKey);
    }

    /** Places whose name or address contains the text (OpenStreetMap has no server-side text search here). */
    static List<NearbyPlaceItem> textFilter(List<NearbyPlaceItem> places, String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return places;
        }
        return places.stream()
                .filter(p -> p.name().toLowerCase(Locale.ROOT).contains(needle)
                        || (p.address() != null && p.address().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
    }

    /** Sample entries matching the category and the name/address text (distance is applied later). */
    List<NearbyPlaceItem> sampleSearch(NearbyCategory category, String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return samples.findAll().stream()
                .filter(s -> category == null || s.getCategory() == category)
                .filter(s -> needle.isEmpty()
                        || s.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || (s.getAddress() != null && s.getAddress().toLowerCase(Locale.ROOT).contains(needle)))
                .map(this::toItem)
                .toList();
    }

    // ---------- Details ----------

    /**
     * Current details of a Google, OpenStreetMap or sample place. For Google the category label comes from the
     * user's favorite if saved; OpenStreetMap places carry their own category from the tags.
     */
    @Transactional(readOnly = true)
    public NearbyPlaceItem details(User user, String placeId) {
        requireValidPlaceId(placeId);
        if (isSampleId(placeId)) {
            return findSample(placeId).map(this::toItem)
                    .orElseThrow(() -> ApiException.notFound("Place not found"));
        }
        if (OverpassService.isOsmId(placeId)) {
            if (!overpass.isEnabled()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "OpenStreetMap place details are turned off on this server");
            }
            try {
                return overpass.details(placeId);
            } catch (OverpassException e) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Live data unavailable: " + e.getMessage());
            }
        }
        if (!google.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Live place details are not available: no Google Places key is set on the server");
        }
        NearbyCategory category = saved.findByUserAndPlaceId(user, placeId)
                .map(NearbySavedPlace::getCategory).orElse(NearbyCategory.OTHER);
        try {
            return google.details(placeId, category);
        } catch (PlacesException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Live data unavailable: " + e.getMessage());
        }
    }

    // ---------- Favorites ----------

    /** The user's saved places, newest first, with current details when they can be fetched. */
    @Transactional(readOnly = true)
    public List<NearbyFavoriteResponse> favorites(User user, Double lat, Double lng) {
        boolean withDistance = lat != null || lng != null;
        if (withDistance) {
            Map<String, String> errors = new LinkedHashMap<>();
            validateCoordinates(lat, lng, errors);
            if (!errors.isEmpty()) {
                throw new NearbyFieldException(errors);
            }
        }
        boolean googleUsable = google.isConfigured();
        boolean osmUsable = overpass.isEnabled();
        List<NearbyFavoriteResponse> out = new ArrayList<>();
        for (NearbySavedPlace f : saved.findByUserOrderByCreatedAtDesc(user)) {
            NearbyPlaceItem place = null;
            if (isSampleId(f.getPlaceId())) {
                place = findSample(f.getPlaceId()).map(this::toItem).orElse(null);
            } else if (OverpassService.isOsmId(f.getPlaceId())) {
                if (osmUsable) {
                    try {
                        place = overpass.details(f.getPlaceId());
                    } catch (OverpassException e) {
                        osmUsable = false; // do not wait on Overpass again for every remaining favorite
                    }
                }
            } else if (googleUsable) {
                try {
                    place = google.details(f.getPlaceId(), f.getCategory());
                } catch (PlacesException e) {
                    googleUsable = false; // do not wait on Google again for every remaining favorite
                }
            }
            if (place != null && withDistance) {
                place = place.withDistanceKm(distanceTo(place, lat, lng));
            }
            out.add(toFavorite(f, place));
        }
        return out;
    }

    /**
     * Saves a place for the user. Saving the same place again returns the existing favorite. Not one transaction on
     * purpose: if a parallel request wins the unique key, the lookup after the failed insert still works.
     */
    public NearbyFavoriteResponse addFavorite(User user, NearbyFavoriteRequest req) {
        String placeId = req.placeId().trim();
        requireValidPlaceId(placeId);
        Optional<NearbySavedPlace> existing = saved.findByUserAndPlaceId(user, placeId);
        if (existing.isPresent()) {
            return toFavorite(existing.get(), null);
        }
        if (isSampleId(placeId) && findSample(placeId).isEmpty()) {
            throw ApiException.notFound("Place not found");
        }
        if (saved.countByUser(user) >= MAX_FAVORITES) {
            throw ApiException.badRequest("You can save up to " + MAX_FAVORITES + " places");
        }
        NearbySavedPlace f = new NearbySavedPlace();
        f.setUser(user);
        f.setPlaceId(placeId);
        f.setName(clip(req.name().trim(), 200));
        f.setCategory(req.category());
        try {
            return toFavorite(saved.save(f), null);
        } catch (DataIntegrityViolationException e) {
            // Saved at the same moment by another request: the unique key kept one row
            return saved.findByUserAndPlaceId(user, placeId).map(s -> toFavorite(s, null)).orElseThrow(() -> e);
        }
    }

    /** Removes a saved place; removing one that is not saved is fine. */
    @Transactional
    public void removeFavorite(User user, String placeId) {
        requireValidPlaceId(placeId);
        saved.findByUserAndPlaceId(user, placeId).ifPresent(saved::delete);
    }

    // ---------- Helpers ----------

    private NearbyFavoriteResponse toFavorite(NearbySavedPlace f, NearbyPlaceItem place) {
        return new NearbyFavoriteResponse(f.getPlaceId(), f.getName(), f.getCategory(), f.getCreatedAt(),
                place != null, place);
    }

    private Optional<NearbySamplePlace> findSample(String placeId) {
        try {
            return samples.findById(Long.parseLong(placeId.substring(SAMPLE_PREFIX.length())));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    NearbyPlaceItem toItem(NearbySamplePlace s) {
        return new NearbyPlaceItem(SAMPLE_PREFIX + s.getId(), s.getName(), s.getCategory(), s.getAddress(),
                s.getLatitude(), s.getLongitude(), null, null,
                openNow(s.getOpeningHours(), LocalTime.ofInstant(clock.get(), zone)), s.getPhone(), null, null, null,
                "sample");
    }

    static boolean isSampleId(String placeId) {
        return placeId != null && placeId.startsWith(SAMPLE_PREFIX);
    }

    private static void requireValidPlaceId(String placeId) {
        if (placeId == null || !placeId.matches(NearbyDtos.PLACE_ID_REGEX)) {
            throw new NearbyFieldException("placeId", "Place id is not valid");
        }
    }

    // ---------- Pure helpers (unit tested) ----------

    /** null or "ALL" (any case) means every category. */
    public static NearbyCategory parseCategory(String value) {
        if (value == null || value.isBlank() || value.trim().equalsIgnoreCase("ALL")) {
            return null;
        }
        return NearbyCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    static void validateCoordinates(Double lat, Double lng, Map<String, String> errors) {
        if (lat == null) {
            errors.put("lat", "Latitude is required");
        } else if (Double.isNaN(lat) || lat < -90 || lat > 90) {
            errors.put("lat", "Latitude must be between -90 and 90");
        }
        if (lng == null) {
            errors.put("lng", "Longitude is required");
        } else if (Double.isNaN(lng) || lng < -180 || lng > 180) {
            errors.put("lng", "Longitude must be between -180 and 180");
        }
    }

    /** Great-circle distance in km. */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0088;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private static Double distanceTo(NearbyPlaceItem p, double lat, double lng) {
        if (p.latitude() == null || p.longitude() == null) {
            return null;
        }
        return Math.round(haversineKm(lat, lng, p.latitude(), p.longitude()) * 100.0) / 100.0;
    }

    /**
     * Adds distanceKm, drops places outside the radius (places without a location are kept), applies the
     * open-now and minimum-rating filters and sorts.
     */
    public static List<NearbyPlaceItem> filterAndSort(List<NearbyPlaceItem> items, double lat, double lng, double radiusKm,
                                               boolean openNowOnly, double minRating, String sort) {
        Comparator<NearbyPlaceItem> byDistance = Comparator.comparing(NearbyPlaceItem::distanceKm,
                Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<NearbyPlaceItem> order = switch (sort) {
            case "rating" -> Comparator.comparing(NearbyPlaceItem::rating,
                    Comparator.nullsLast(Comparator.<Double>reverseOrder())).thenComparing(byDistance);
            case "name" -> Comparator.comparing((NearbyPlaceItem p) -> p.name().toLowerCase(Locale.ROOT))
                    .thenComparing(byDistance);
            default -> byDistance;
        };
        return items.stream()
                .map(p -> p.withDistanceKm(distanceTo(p, lat, lng)))
                .filter(p -> p.distanceKm() == null || p.distanceKm() <= radiusKm)
                .filter(p -> !openNowOnly || Boolean.TRUE.equals(p.openNow()))
                .filter(p -> minRating <= 0 || (p.rating() != null && p.rating() >= minRating))
                .sorted(order)
                .toList();
    }

    /** "Open 24 hours" is always open; "Daily 09:00-21:00" is checked against now; anything else is unknown. */
    static Boolean openNow(String hours, LocalTime now) {
        if (hours == null || hours.isBlank()) {
            return null;
        }
        if (hours.toLowerCase(Locale.ROOT).contains("24 hours")) {
            return true;
        }
        Matcher m = HOURS.matcher(hours);
        if (!m.find()) {
            return null;
        }
        try {
            LocalTime open = LocalTime.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            LocalTime close = LocalTime.of(Integer.parseInt(m.group(3)) % 24, Integer.parseInt(m.group(4)));
            if (close.isAfter(open)) {
                return !now.isBefore(open) && now.isBefore(close);
            }
            return !now.isBefore(open) || now.isBefore(close); // past midnight
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
