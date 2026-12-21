// Searches places with Google Places.
// Feature: Nearby Services.
package com.pettis.nearby.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.pettis.nearby.dto.NearbyDtos;
import com.pettis.nearby.dto.NearbyDtos.NearbyPlaceItem;
import com.pettis.nearby.model.NearbyCategory;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Talks to the Google Places API (New) for the Nearby Services Map (Module 2, Anik).
 * <ul>
 *   <li>VET_CLINIC and PET_STORE: POST {baseUrl}/places:searchNearby (includedTypes, locationRestriction circle,
 *       DISTANCE ranking). "All categories" runs both and merges them.</li>
 *   <li>PET_HOSPITAL, GROOMING, TRAINING_BOARDING and free text: POST {baseUrl}/places:searchText with a
 *       locationBias circle.</li>
 *   <li>Details: GET {baseUrl}/places/{placeId}.</li>
 * </ul>
 * The key goes only in the {@code X-Goog-Api-Key} header (never in the URL), is never logged and never appears in
 * an error message. Successful answers are cached in memory for {@code nearby.cache-minutes} per
 * (lat/lng rounded to 3 decimals, category, radius, query), with a size cap, to protect the quota.
 * Every failure throws {@link PlacesException} with a short, user-safe message.
 */
@Service
public class GooglePlacesService {

    private static final Logger log = LoggerFactory.getLogger(GooglePlacesService.class);

    static final int MAX_RESULTS = 20;
    static final int MAX_CACHE_ENTRIES = 500;
    static final String SEARCH_FIELDS = "places.id,places.displayName,places.formattedAddress,places.location,"
            + "places.rating,places.userRatingCount,places.googleMapsUri,places.websiteUri,"
            + "places.nationalPhoneNumber,places.currentOpeningHours";
    /** Same fields for a single place (no "places." prefix). */
    static final String DETAIL_FIELDS = SEARCH_FIELDS.replace("places.", "");

    /** A Places call failed; the message is short, readable and never contains the key. */
    public static class PlacesException extends RuntimeException {
        public PlacesException(String message) {
            super(message);
        }
    }

    private record CacheEntry(Object value, Instant expiresAt) {}

    private final NearbyProperties props;
    private final RestClient http;
    private final Supplier<Instant> clock;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Autowired
    public GooglePlacesService(NearbyProperties props) {
        this(props, Instant::now);
    }

    /** For tests: lets the cache clock be moved forward. */
    public GooglePlacesService(NearbyProperties props, Supplier<Instant> clock) {
        this.props = props;
        this.clock = clock;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().requestFactory(factory).build();
        if (props.isPlacesConfigured()) {
            log.info("Nearby Services Map: Google Places is on");
        } else {
            log.warn("GOOGLE_PLACES_API_KEY is not set. Nearby services use OpenStreetMap and saved places instead.");
        }
    }

    public boolean isConfigured() {
        return props.isPlacesConfigured();
    }

    /**
     * Places around a point. category null means "all"; q (optional) turns it into a text search.
     * Items have no distance yet; NearbyPlaceService adds it.
     */
    @SuppressWarnings("unchecked")
    public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory category, String q) {
        requireConfigured();
        String query = q == null ? "" : q.trim();
        double rLat = round3(lat);
        double rLng = round3(lng);
        String key = cacheKey(rLat, rLng, category, radiusKm, query);
        Object hit = cached(key);
        if (hit != null) {
            return (List<NearbyPlaceItem>) hit;
        }

        double radiusM = radiusKm * 1000.0;
        List<NearbyPlaceItem> result;
        if (!query.isEmpty()) {
            String text = category == null ? query : textQueryFor(category) + " " + query;
            result = parse(post("/places:searchText", textBody(text, rLat, rLng, radiusM)),
                    category == null ? NearbyCategory.OTHER : category);
        } else if (category == null) {
            // "All": the two type-based searches, merged without duplicates (first category wins)
            Map<String, NearbyPlaceItem> merged = new LinkedHashMap<>();
            for (NearbyCategory c : List.of(NearbyCategory.VET_CLINIC, NearbyCategory.PET_STORE)) {
                for (NearbyPlaceItem p : parse(post("/places:searchNearby",
                        nearbyBody(includedTypeFor(c), rLat, rLng, radiusM)), c)) {
                    merged.putIfAbsent(p.placeId(), p);
                }
            }
            result = new ArrayList<>(merged.values());
        } else if (includedTypeFor(category) != null) {
            result = parse(post("/places:searchNearby", nearbyBody(includedTypeFor(category), rLat, rLng, radiusM)),
                    category);
        } else {
            result = parse(post("/places:searchText", textBody(textQueryFor(category), rLat, rLng, radiusM)),
                    category);
        }
        List<NearbyPlaceItem> stored = List.copyOf(result);
        remember(key, stored);
        return stored;
    }

    /** Current details of one Google place (cached). category is only a label for the result. */
    public NearbyPlaceItem details(String placeId, NearbyCategory category) {
        requireConfigured();
        if (placeId == null || !placeId.matches(NearbyDtos.PLACE_ID_REGEX)) {
            throw new PlacesException("Place id is not valid");
        }
        NearbyCategory c = category == null ? NearbyCategory.OTHER : category;
        String key = "details|" + placeId;
        Object hit = cached(key);
        if (hit != null) {
            return ((NearbyPlaceItem) hit).withCategory(c);
        }
        JsonNode body = call(() -> http.get()
                .uri(props.getPlacesBaseUrl() + "/places/{id}", placeId)
                .header("X-Goog-Api-Key", props.getPlacesApiKey())
                .header("X-Goog-FieldMask", DETAIL_FIELDS)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(JsonNode.class));
        NearbyPlaceItem item = parsePlace(body, c);
        if (item == null) {
            throw new PlacesException("Google Places returned an empty response");
        }
        remember(key, item);
        return item;
    }

    // ---------- HTTP ----------

    // ===== IMPORTANT: external call to Google Places =====
    private JsonNode post(String path, Map<String, Object> body) {
        return call(() -> http.post()
                .uri(props.getPlacesBaseUrl() + path)
                .header("X-Goog-Api-Key", props.getPlacesApiKey())
                .header("X-Goog-FieldMask", SEARCH_FIELDS)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class));
    }

    /** Runs one request and turns every failure into a PlacesException (no body or key is ever logged). */
    private JsonNode call(Supplier<JsonNode> request) {
        JsonNode body;
        try {
            body = request.get();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("Google Places call failed: HTTP {}", status);
            throw new PlacesException(messageForStatus(status));
        } catch (ResourceAccessException e) {
            log.warn("Google Places call failed: network error or timeout");
            throw new PlacesException("Google Places did not respond in time");
        } catch (RuntimeException e) {
            log.warn("Google Places call failed: {}", e.getClass().getSimpleName());
            throw new PlacesException("Google Places request failed");
        }
        if (body == null || body.isNull() || body.isMissingNode()) {
            throw new PlacesException("Google Places returned an empty response");
        }
        return body;
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new PlacesException("Google Places key is not set");
        }
    }

    // ---------- Cache ----------

    private Object cached(String key) {
        CacheEntry e = cache.get(key);
        if (e != null && clock.get().isBefore(e.expiresAt())) {
            return e.value();
        }
        return null;
    }

    private void remember(String key, Object value) {
        int minutes = props.getCacheMinutes();
        if (minutes <= 0) {
            return;
        }
        Instant now = clock.get();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(e -> !now.isBefore(e.expiresAt()));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CacheEntry(value, now.plus(Duration.ofMinutes(minutes))));
    }

    int cacheSize() {
        return cache.size();
    }

    // ---------- Pure helpers (unit tested) ----------

    static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    static String cacheKey(double lat, double lng, NearbyCategory category, double radiusKm, String query) {
        return String.format(Locale.ROOT, "%.3f|%.3f|%s|%.1f|%s", lat, lng, category == null ? "ALL" : category.name(),
                radiusKm, query == null ? "" : query.trim().toLowerCase(Locale.ROOT));
    }

    /** Google place type for a type-based nearby search, or null when the category uses a text search. */
    static String includedTypeFor(NearbyCategory c) {
        return switch (c) {
            case VET_CLINIC -> "veterinary_care";
            case PET_STORE -> "pet_store";
            default -> null;
        };
    }

    static String textQueryFor(NearbyCategory c) {
        return switch (c) {
            case VET_CLINIC -> "veterinary clinic";
            case PET_HOSPITAL -> "animal hospital";
            case PET_STORE -> "pet store";
            case GROOMING -> "pet grooming";
            case TRAINING_BOARDING -> "dog training OR pet boarding";
            case OTHER -> "pet services";
        };
    }

    static Map<String, Object> nearbyBody(String type, double lat, double lng, double radiusM) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("includedTypes", List.of(type));
        body.put("maxResultCount", MAX_RESULTS);
        body.put("rankPreference", "DISTANCE");
        body.put("locationRestriction", Map.of("circle", circle(lat, lng, radiusM)));
        return body;
    }

    static Map<String, Object> textBody(String text, double lat, double lng, double radiusM) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("textQuery", text);
        body.put("pageSize", MAX_RESULTS);
        body.put("locationBias", Map.of("circle", circle(lat, lng, radiusM)));
        return body;
    }

    private static Map<String, Object> circle(double lat, double lng, double radiusM) {
        return Map.of("center", Map.of("latitude", lat, "longitude", lng), "radius", radiusM);
    }

    /** Reads places[*] of a search response as OTHER. Never throws; {} (no results) gives an empty list. */
    public static List<NearbyPlaceItem> parse(JsonNode response) {
        return parse(response, NearbyCategory.OTHER);
    }

    /** Reads places[*] of a search response. Skips entries without an id. Never throws. */
    public static List<NearbyPlaceItem> parse(JsonNode response, NearbyCategory category) {
        List<NearbyPlaceItem> out = new ArrayList<>();
        if (response == null) {
            return out;
        }
        JsonNode places = response.path("places");
        if (!places.isArray()) {
            return out;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode p : places) {
            NearbyPlaceItem item = parsePlace(p, category);
            if (item != null && seen.add(item.placeId())) {
                out.add(item);
            }
        }
        return out;
    }

    /** One Place object, or null when it has no usable id. Every other field may be missing. */
    public static NearbyPlaceItem parsePlace(JsonNode p, NearbyCategory category) {
        if (p == null || !p.isObject()) {
            return null;
        }
        String id = p.path("id").asText("");
        if (!id.matches(NearbyDtos.PLACE_ID_REGEX)) {
            return null;
        }
        String name = clip(p.path("displayName").path("text").asText("").trim(), 200);
        if (name.isEmpty()) {
            name = "Unnamed place";
        }
        JsonNode loc = p.path("location");
        Double lat = number(loc.path("latitude"));
        Double lng = number(loc.path("longitude"));
        if (lat == null || lng == null || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            lat = null;
            lng = null;
        }
        Double rating = number(p.path("rating"));
        JsonNode countNode = p.path("userRatingCount");
        Integer ratingCount = countNode.isNumber() ? countNode.asInt() : null;
        JsonNode openNode = p.path("currentOpeningHours").path("openNow");
        Boolean openNow = openNode.isBoolean() ? openNode.asBoolean() : null;
        return new NearbyPlaceItem(id, name, category == null ? NearbyCategory.OTHER : category,
                blankToNull(clip(p.path("formattedAddress").asText(""), 300)), lat, lng, rating, ratingCount, openNow,
                blankToNull(clip(p.path("nationalPhoneNumber").asText(""), 40)),
                httpUrl(p.path("websiteUri").asText("")), httpUrl(p.path("googleMapsUri").asText("")), null, "google");
    }

    /** Short, user-safe text for an HTTP error status from Google Places (never the key). */
    public static String messageForStatus(int status) {
        return switch (status) {
            case 403 -> "Google Places refused the server key (check the key restrictions and billing)";
            case 400, 401 -> "Google Places rejected the request or the key";
            case 404 -> "Google Places could not find that place";
            case 429 -> "Google Places quota exceeded";
            default -> status >= 500 ? "Google Places is temporarily unavailable"
                    : "Google Places request failed (HTTP " + status + ")";
        };
    }

    private static Double number(JsonNode n) {
        return n.isNumber() ? n.asDouble() : null;
    }

    /** Only plain http(s) links are passed on (never javascript: or data: URLs). */
    static String httpUrl(String s) {
        String t = s == null ? "" : s.trim();
        String lower = t.toLowerCase(Locale.ROOT);
        if ((lower.startsWith("https://") || lower.startsWith("http://")) && t.length() <= 600) {
            return t;
        }
        return null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
