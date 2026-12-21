// Searches places with OpenStreetMap.
// Feature: Nearby Services.
package com.pettis.nearby.external;

import com.pettis.nearby.dto.NearbyDtos.NearbyPlaceItem;
import com.pettis.nearby.model.NearbyCategory;
import com.pettis.nearby.service.NearbyPlaceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
 * Free OpenStreetMap provider for the Nearby Services Map (Module 2, Anik), through the public Overpass API. No key
 * and no paid service. Used by {@link NearbyPlaceService} when Google Places is not configured or fails.
 * <ul>
 *   <li>Search: POST {nearby.overpass.url} with form field {@code data=<Overpass QL>}, asking for nodes, ways and
 *       relations ("out center") with pet-related tags inside a circle around the search point.</li>
 *   <li>Details: the same endpoint with {@code node(id)} / {@code way(id)} / {@code relation(id)}.</li>
 * </ul>
 * OpenStreetMap has no ratings and no reliable "open now", so rating, ratingCount and openNow are always null; the
 * raw {@code opening_hours} text is passed on instead. Answers are cached in memory for 5 minutes per
 * (lat/lng rounded to 3 decimals, radius, category), with a size cap. Every failure (timeout, HTTP error, bad JSON)
 * throws {@link OverpassException} with a short, user-safe message, so the caller can fall back to the stored copy
 * of real places (nearby_real_places). Pet hospitals have no OpenStreetMap tag of their own: a veterinary place whose
 * name contains "hospital" is classed as PET_HOSPITAL (taken from the real name, nothing is invented).
 */
@Service
public class OverpassService {

    private static final Logger log = LoggerFactory.getLogger(OverpassService.class);

    public static final String SOURCE = "openstreetmap";
    public static final String ID_PREFIX = "osm-";
    public static final String UNNAMED = "Unnamed pet service";
    public static final String USER_AGENT = "Pettis-Student-Project/1.0 (Nearby Pet Services; university project)";
    public static final Duration CACHE_TTL = Duration.ofMinutes(5);
    static final int MAX_CACHE_ENTRIES = 300;
    static final int MAX_RESULTS = 150;

    private static final Pattern OSM_ID = Pattern.compile("osm-(node|way|relation)-(\\d{1,19})");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** An Overpass call failed; the message is short and readable. */
    public static class OverpassException extends RuntimeException {
        public OverpassException(String message) {
            super(message);
        }
    }

    /** One OSM tag selector (key=value) and the category it maps to. */
    record TagRule(String key, String value, NearbyCategory category) {}

    /** The tags that are queried, in classification order. Anything else found is OTHER. */
    static final List<TagRule> RULES = List.of(
            new TagRule("amenity", "veterinary", NearbyCategory.VET_CLINIC),
            new TagRule("shop", "pet", NearbyCategory.PET_STORE),
            new TagRule("shop", "pet_grooming", NearbyCategory.GROOMING),
            new TagRule("amenity", "animal_boarding", NearbyCategory.TRAINING_BOARDING),
            new TagRule("amenity", "animal_shelter", NearbyCategory.TRAINING_BOARDING),
            new TagRule("amenity", "animal_training", NearbyCategory.TRAINING_BOARDING),
            new TagRule("shop", "animal_feed", NearbyCategory.OTHER));

    private record CacheEntry(Object value, Instant expiresAt) {}

    private final NearbyProperties props;
    private final RestClient http;
    private final Supplier<Instant> clock;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Autowired
    public OverpassService(NearbyProperties props) {
        this(props, Instant::now);
    }

    /** For tests: lets the cache clock be moved forward. */
    public OverpassService(NearbyProperties props, Supplier<Instant> clock) {
        this.props = props;
        this.clock = clock;
        int timeout = props.getOverpass().getTimeoutSeconds();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(timeout + 2L)); // Overpass gets [timeout:N]; allow for transfer
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public boolean isEnabled() {
        return props.getOverpass().isEnabled();
    }

    /**
     * Pet services within radiusKm of the point, nearest first, each with distanceKm set. category null means all.
     * PET_HOSPITAL asks for veterinary places and keeps those named "... hospital".
     */
    @SuppressWarnings("unchecked")
    public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory category) {
        requireEnabled();
        List<TagRule> rules = rulesFor(category);
        if (rules.isEmpty()) {
            return List.of();
        }
        double rLat = round3(lat);
        double rLng = round3(lng);
        String key = cacheKey(rLat, rLng, radiusKm, category);
        List<NearbyPlaceItem> places = (List<NearbyPlaceItem>) cached(key);
        if (places == null) {
            // Ask a little wider than the radius so rounding the point never loses a place at the edge
            int radiusM = (int) Math.ceil(radiusKm * 1000.0) + 200;
            places = List.copyOf(parse(readJson(fetch(searchQuery(rLat, rLng, radiusM, rules, timeoutSeconds())))));
            remember(key, places);
        }
        return withinRadius(places, lat, lng, radiusKm, category);
    }

    /** One OpenStreetMap place by its "osm-{type}-{id}" id (cached), or an OverpassException if it is not found. */
    public NearbyPlaceItem details(String placeId) {
        requireEnabled();
        Matcher m = placeId == null ? null : OSM_ID.matcher(placeId);
        if (m == null || !m.matches()) {
            throw new OverpassException("Not an OpenStreetMap place id");
        }
        String key = "details|" + placeId;
        Object hit = cached(key);
        if (hit != null) {
            return (NearbyPlaceItem) hit;
        }
        String query = "[out:json][timeout:" + timeoutSeconds() + "];" + m.group(1) + "(" + m.group(2) + ");"
                + "out tags center;";
        List<NearbyPlaceItem> found = parse(readJson(fetch(query)));
        if (found.isEmpty()) {
            throw new OverpassException("OpenStreetMap could not find that place");
        }
        remember(key, found.get(0));
        return found.get(0);
    }

    public static boolean isOsmId(String placeId) {
        return placeId != null && placeId.startsWith(ID_PREFIX);
    }

    // ---------- HTTP ----------

    // ===== IMPORTANT: external call to OpenStreetMap =====
    /** POSTs the query and returns the raw JSON text. Overridden in tests (no network). */
    protected String fetch(String query) {
        String body;
        try {
            body = http.post()
                    .uri(props.getOverpass().getUrl())
                    .header("User-Agent", USER_AGENT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("Overpass call failed: HTTP {}", status);
            throw new OverpassException(messageForStatus(status));
        } catch (ResourceAccessException e) {
            log.warn("Overpass call failed: network error or timeout");
            throw new OverpassException("OpenStreetMap (Overpass) did not respond in time");
        } catch (RuntimeException e) {
            log.warn("Overpass call failed: {}", e.getClass().getSimpleName());
            throw new OverpassException("OpenStreetMap (Overpass) request failed");
        }
        if (body == null || body.isBlank()) {
            throw new OverpassException("OpenStreetMap (Overpass) returned an empty response");
        }
        return body;
    }

    private static JsonNode readJson(String body) {
        try {
            JsonNode json = JSON.readTree(body);
            if (json == null || !json.isObject()) {
                throw new OverpassException("OpenStreetMap (Overpass) returned an unexpected response");
            }
            // Overpass reports a server-side timeout or overload as "remark" with an empty element list
            String remark = json.path("remark").asText("");
            if (json.path("elements").isEmpty() && remark.toLowerCase(Locale.ROOT).contains("runtime error")) {
                throw new OverpassException("OpenStreetMap (Overpass) is busy, try again later");
            }
            return json;
        } catch (OverpassException e) {
            throw e;
        } catch (Exception e) {
            throw new OverpassException("OpenStreetMap (Overpass) returned an unexpected response");
        }
    }

    private void requireEnabled() {
        if (!isEnabled()) {
            throw new OverpassException("OpenStreetMap fallback is turned off");
        }
    }

    private int timeoutSeconds() {
        return props.getOverpass().getTimeoutSeconds();
    }

    // ---------- Cache (5 minutes) ----------

    private Object cached(String key) {
        CacheEntry e = cache.get(key);
        if (e != null && clock.get().isBefore(e.expiresAt())) {
            return e.value();
        }
        return null;
    }

    private void remember(String key, Object value) {
        Instant now = clock.get();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(e -> !now.isBefore(e.expiresAt()));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CacheEntry(value, now.plus(CACHE_TTL)));
    }

    int cacheSize() {
        return cache.size();
    }

    // ---------- Pure helpers (unit tested) ----------

    static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    static String cacheKey(double lat, double lng, double radiusKm, NearbyCategory category) {
        return String.format(Locale.ROOT, "%.3f|%.3f|%.1f|%s", lat, lng, radiusKm,
                category == null ? "ALL" : category.name());
    }

    /** The tag rules to query for a category (all of them for null; PET_HOSPITAL uses the veterinary tag). */
    static List<TagRule> rulesFor(NearbyCategory category) {
        NearbyCategory asked = category == NearbyCategory.PET_HOSPITAL ? NearbyCategory.VET_CLINIC : category;
        return RULES.stream().filter(r -> asked == null || r.category() == asked).toList();
    }

    /** Overpass QL: nodes, ways and relations with any of the tags within radiusM metres, with centres. */
    static String searchQuery(double lat, double lng, int radiusM, List<TagRule> rules, int timeoutSeconds) {
        String around = String.format(Locale.ROOT, "(around:%d,%.6f,%.6f)", radiusM, lat, lng);
        return "[out:json][timeout:" + timeoutSeconds + "];(" + selectors(rules, around) + ");out tags center "
                + MAX_RESULTS + ";";
    }

    /**
     * Overpass QL for every pet tag inside a bounding box (south, west, north, east), with centres and no result
     * cap. Used by the one-time importer, one tile at a time.
     */
    public static String boxQuery(double south, double west, double north, double east, int timeoutSeconds) {
        String box = String.format(Locale.ROOT, "(%.4f,%.4f,%.4f,%.4f)", south, west, north, east);
        return "[out:json][timeout:" + timeoutSeconds + "];(" + selectors(RULES, box) + ");out tags center;";
    }

    private static String selectors(List<TagRule> rules, String filter) {
        return rules.stream()
                .flatMap(r -> Stream.of("node", "way", "relation")
                        .map(t -> t + "[\"" + r.key() + "\"=\"" + r.value() + "\"]" + filter + ";"))
                .collect(Collectors.joining());
    }

    /**
     * The category of an element from its tags; pet-related elements that match no rule are OTHER. A veterinary
     * place whose own name says "hospital" is PET_HOSPITAL.
     */
    static NearbyCategory classify(JsonNode tags) {
        for (TagRule r : RULES) {
            if (r.value().equals(tags.path(r.key()).asText(""))) {
                if (r.category() == NearbyCategory.VET_CLINIC && isHospitalName(tags)) {
                    return NearbyCategory.PET_HOSPITAL;
                }
                return r.category();
            }
        }
        return NearbyCategory.OTHER;
    }

    private static boolean isHospitalName(JsonNode tags) {
        for (String k : new String[] {"name", "name:en"}) {
            if (tags.path(k).asText("").toLowerCase(Locale.ROOT).contains("hospital")) {
                return true;
            }
        }
        return false;
    }

    /** Reads elements[*] of an Overpass response. Skips elements without an id or a location. Never throws. */
    public static List<NearbyPlaceItem> parse(JsonNode response) {
        List<NearbyPlaceItem> out = new ArrayList<>();
        if (response == null || !response.path("elements").isArray()) {
            return out;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode e : response.path("elements")) {
            NearbyPlaceItem item = parseElement(e);
            if (item != null && seen.add(item.placeId())) {
                out.add(item);
            }
        }
        return out;
    }

    /** One node, way or relation, or null when it has no usable id or location. No distance yet. */
    public static NearbyPlaceItem parseElement(JsonNode e) {
        if (e == null || !e.isObject()) {
            return null;
        }
        String type = e.path("type").asText("");
        if (!type.equals("node") && !type.equals("way") && !type.equals("relation")) {
            return null;
        }
        if (!e.path("id").canConvertToLong() || e.path("id").asLong() <= 0) {
            return null;
        }
        long id = e.path("id").asLong();
        JsonNode point = type.equals("node") ? e : e.path("center");
        Double lat = point.path("lat").isNumber() ? point.path("lat").asDouble() : null;
        Double lng = point.path("lon").isNumber() ? point.path("lon").asDouble() : null;
        if (lat == null || lng == null || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            return null; // nothing to put on the map or measure
        }
        JsonNode tags = e.path("tags");
        String name = firstTag(tags, "name", "name:en", "brand");
        if (name == null) {
            name = UNNAMED;
        }
        String phone = firstTag(tags, "phone", "contact:phone", "contact:mobile");
        if (phone != null && phone.contains(";")) {
            phone = phone.substring(0, phone.indexOf(';')).trim(); // OSM lists several numbers with ";"
        }
        return new NearbyPlaceItem(ID_PREFIX + type + "-" + id, clip(name, 200), classify(tags), address(tags),
                lat, lng, null, null, null, phone == null ? null : clip(phone, 40),
                website(firstTag(tags, "website", "contact:website", "url")),
                "https://www.openstreetmap.org/" + type + "/" + id, null, SOURCE,
                clipOrNull(firstTag(tags, "opening_hours"), 200));
    }

    /** "House Street, Suburb, City Postcode" from addr:* tags (or addr:full), or null when there are none. */
    public static String address(JsonNode tags) {
        String full = firstTag(tags, "addr:full");
        if (full != null) {
            return clip(full, 300);
        }
        String street = Stream.of(firstTag(tags, "addr:housenumber"), firstTag(tags, "addr:street"))
                .filter(s -> s != null).collect(Collectors.joining(" "));
        String cityLine = Stream.of(firstTag(tags, "addr:city"), firstTag(tags, "addr:postcode"))
                .filter(s -> s != null).collect(Collectors.joining(" "));
        String joined = Stream.of(street, firstTag(tags, "addr:suburb"), cityLine)
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(", "));
        return joined.isBlank() ? null : clip(joined, 300);
    }

    /** Only http(s) links; a bare "www.example.com" (common in OSM) becomes https://. */
    static String website(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        if (!t.contains("://") && t.toLowerCase(Locale.ROOT).startsWith("www.")) {
            t = "https://" + t;
        }
        return GooglePlacesService.httpUrl(t);
    }

    /**
     * Adds distanceKm (haversine from the search point), keeps places within the radius and of the category
     * (null = all) and sorts nearest first.
     */
    static List<NearbyPlaceItem> withinRadius(List<NearbyPlaceItem> places, double lat, double lng, double radiusKm,
                                              NearbyCategory category) {
        return places.stream()
                .filter(p -> category == null || p.category() == category)
                .map(p -> {
                    double meters = NearbyPlaceService.haversineKm(lat, lng, p.latitude(), p.longitude()) * 1000.0;
                    return p.withDistanceKm(Math.round(meters / 10.0) / 100.0);
                })
                .filter(p -> p.distanceKm() <= radiusKm)
                .sorted(Comparator.comparing(NearbyPlaceItem::distanceKm))
                .toList();
    }

    public static String messageForStatus(int status) {
        return switch (status) {
            case 429 -> "OpenStreetMap (Overpass) is rate limiting this server, try again in a minute";
            case 400 -> "OpenStreetMap (Overpass) rejected the query";
            default -> status >= 500 ? "OpenStreetMap (Overpass) is busy or unavailable"
                    : "OpenStreetMap (Overpass) request failed (HTTP " + status + ")";
        };
    }

    private static String firstTag(JsonNode tags, String... keys) {
        for (String k : keys) {
            String v = tags.path(k).asText("").trim();
            if (!v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private static String clipOrNull(String s, int max) {
        return s == null ? null : clip(s, max);
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
