// Searches places, works out the distance and saves favourites.
// Feature: Nearby Services.
package com.pettis.nearby.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.nearby.dto.NearbyDtos;
import com.pettis.nearby.dto.NearbyDtos.*;
import com.pettis.nearby.exception.NearbyFieldException;
import com.pettis.nearby.external.GooglePlacesService;
import com.pettis.nearby.external.GooglePlacesService.PlacesException;
import com.pettis.nearby.external.NearbyProperties;
import com.pettis.nearby.external.OverpassService;
import com.pettis.nearby.external.OverpassService.OverpassException;
import com.pettis.nearby.model.NearbyCategory;
import com.pettis.nearby.model.NearbyRealPlace;
import com.pettis.nearby.model.NearbySavedPlace;
import com.pettis.nearby.repository.NearbyRealPlaceRepository;
import com.pettis.nearby.repository.NearbySavedPlaceRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nearby Services Map (Module 2, Anik). Provider order for a search:
 * <ol>
 *   <li>Google Places, when the server key is set and the call works (source GOOGLE);</li>
 *   <li>otherwise live OpenStreetMap through the free Overpass API, when enabled and the call works
 *       (OPENSTREETMAP);</li>
 *   <li>otherwise the stored copy of real OpenStreetMap places for Greater Dhaka, filled by
 *       {@link NearbyRealPlaceImporter} (OPENSTREETMAP_STORED).</li>
 * </ol>
 * The old fictional sample places are never returned any more (their table is kept, untouched). When nothing can
 * answer, the result is an empty list with source NONE and a notice; a provider problem never becomes a 500.
 * Favorites store only the place id, a name and the category.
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
    public static final String SOURCE_STORED = "OPENSTREETMAP_STORED";
    public static final String SOURCE_NONE = "NONE";

    public static final String NOTICE_OSM = "Real places from OpenStreetMap (community data, may be incomplete)";
    static final String NOTICE_OSM_NO_RATING_FILTER =
            " The minimum rating filter is not applied because OpenStreetMap has no ratings.";
    static final String NOTICE_OSM_NO_OPEN_NOW =
            " Opening status is not known for OpenStreetMap places, so \"Open now\" hides them.";
    static final String NOTICE_STORED =
            " Live OpenStreetMap was not available, so this is the copy saved on the server.";
    static final String NOTICE_NONE =
            "Live place data is not available right now. Please try again in a minute.";

    private final NearbyProperties props;
    private final GooglePlacesService google;
    private final OverpassService overpass;
    private final NearbyRealPlaceRepository stored;
    private final NearbySavedPlaceRepository saved;

    public NearbyPlaceService(NearbyProperties props, GooglePlacesService google, OverpassService overpass,
                              NearbyRealPlaceRepository stored, NearbySavedPlaceRepository saved) {
        this.props = props;
        this.google = google;
        this.overpass = overpass;
        this.stored = stored;
        this.saved = saved;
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
     * Validates, then searches Google (when configured), else live OpenStreetMap (when enabled), else the stored
     * real places. Never throws for a provider problem.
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
            } catch (OverpassException e) {
                osmProblem = e.getMessage();
            }
        }
        if (raw == null) {
            raw = storedSearch(lat, lng, radius, cat, query);
            source = raw.isEmpty() ? SOURCE_NONE : SOURCE_STORED;
        }

        String notice = null;
        if (!SOURCE_GOOGLE.equals(source)) {
            StringBuilder n = new StringBuilder(SOURCE_NONE.equals(source) ? NOTICE_NONE : NOTICE_OSM + ".");
            if (SOURCE_STORED.equals(source)) {
                n.append(NOTICE_STORED);
            }
            if (googleProblem != null) {
                n.append(" Google Places was unavailable (").append(googleProblem).append(").");
            }
            if (osmProblem != null) {
                n.append(" OpenStreetMap: ").append(osmProblem).append('.');
            }
            if (!SOURCE_NONE.equals(source)) {
                if (min > 0) {
                    n.append(NOTICE_OSM_NO_RATING_FILTER);
                }
                if (Boolean.TRUE.equals(openNow)) {
                    n.append(NOTICE_OSM_NO_OPEN_NOW);
                }
            }
            notice = n.toString();
        }

        // OpenStreetMap has no ratings: the minimum rating filter is skipped instead of hiding every place
        double ratingFilter = SOURCE_GOOGLE.equals(source) ? min : 0;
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

    /** Stored real places in the box around the circle, of the category and text (distance is applied later). */
    List<NearbyPlaceItem> storedSearch(double lat, double lng, double radiusKm, NearbyCategory category, String query) {
        double dLat = radiusKm / 111.0;
        double dLng = radiusKm / (111.0 * Math.max(0.1, Math.cos(Math.toRadians(lat))));
        try {
            List<NearbyRealPlace> rows = category == null
                    ? stored.findInBox(lat - dLat, lng - dLng, lat + dLat, lng + dLng)
                    : stored.findInBoxAndCategory(lat - dLat, lng - dLng, lat + dLat, lng + dLng, category);
            return textFilter(rows.stream().map(NearbyPlaceService::toItem).toList(), query);
        } catch (RuntimeException e) {
            return List.of(); // the table is a last resort; a database problem shows the "not available" notice
        }
    }

    // ---------- Details ----------

    /**
     * Current details of a Google or OpenStreetMap place. For Google the category label comes from the user's
     * favorite if saved; OpenStreetMap places carry their own category from the tags, and fall back to the stored
     * copy when Overpass is down. Old sample ids are not served any more (404).
     */
    @Transactional(readOnly = true)
    public NearbyPlaceItem details(User user, String placeId) {
        requireValidPlaceId(placeId);
        if (isSampleId(placeId)) {
            throw ApiException.notFound("Place not found");
        }
        if (OverpassService.isOsmId(placeId)) {
            NearbyPlaceItem place = osmDetails(placeId, overpass.isEnabled());
            if (place == null) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Live data unavailable: OpenStreetMap could not be reached for this place");
            }
            return place;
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

    /** Live Overpass details (when asked), else the stored copy, else null. */
    private NearbyPlaceItem osmDetails(String placeId, boolean tryLive) {
        if (tryLive) {
            try {
                return overpass.details(placeId);
            } catch (OverpassException e) {
                // fall through to the stored copy
            }
        }
        try {
            return stored.findByOsmId(placeId).map(NearbyPlaceService::toItem).orElse(null);
        } catch (RuntimeException e) {
            return null;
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
                place = null; // an old sample favorite: listed with its saved name, no details
            } else if (OverpassService.isOsmId(f.getPlaceId())) {
                if (osmUsable) {
                    try {
                        place = overpass.details(f.getPlaceId());
                    } catch (OverpassException e) {
                        osmUsable = false; // do not wait on Overpass again for every remaining favorite
                    }
                }
                if (place == null) {
                    place = osmDetails(f.getPlaceId(), false);
                }
            } else if (googleUsable) {
                try {
                    place = google.details(f.getPlaceId(), f.getCategory());
                } catch (PlacesException e) {
                    googleUsable = false; // do not wait on Google again for every remaining favorite
                }
            }
            if (place != null && lat != null && lng != null) { // withDistance: both were validated above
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
        if (isSampleId(placeId)) {
            throw ApiException.notFound("Place not found"); // sample places are not offered any more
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

    /** A stored OpenStreetMap row as a place: no rating and no open-now, exactly like the live answer. */
    static NearbyPlaceItem toItem(NearbyRealPlace p) {
        String[] parts = p.getOsmId().split("-", 3); // osm-{type}-{id}
        String mapsUrl = parts.length == 3 ? "https://www.openstreetmap.org/" + parts[1] + "/" + parts[2] : null;
        return new NearbyPlaceItem(p.getOsmId(), p.getName(), p.getCategory(), p.getAddress(), p.getLatitude(),
                p.getLongitude(), null, null, null, p.getPhone(), p.getWebsite(), mapsUrl, null, OverpassService.SOURCE,
                p.getOpeningHours());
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

    // ===== IMPORTANT: distance between two points on the map in km =====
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

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
