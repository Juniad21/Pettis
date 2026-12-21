// Copies real places from OpenStreetMap into our own table.
// Feature: Nearby Services.
package com.pettis.nearby.external;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.nearby.dto.NearbyDtos.NearbyPlaceItem;
import com.pettis.nearby.model.NearbyCategory;
import com.pettis.nearby.model.NearbyRealPlace;
import com.pettis.nearby.repository.NearbyRealPlaceRepository;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Copies real pet-service places (vets, pet hospitals, pet shops, groomers, boarding) for Greater Dhaka from
 * OpenStreetMap (Overpass API) into nearby_real_places, the last fallback of the Nearby Services Map.
 * <ul>
 *   <li>Runs only when the demo data seeder calls it (app.seed.enabled=true), never on a normal startup.</li>
 *   <li>Bounding box S 23.65, W 90.30, N 23.90, E 90.50 split into 6 tiles, one request per tile, with a pause
 *       between requests and the project User-Agent (polite use of a free public service).</li>
 *   <li>Upsert by osm id ("osm-{type}-{id}"): running it again updates rows and never duplicates them.</li>
 *   <li>Places without a name are skipped; nothing is invented (no ratings, no open-now, no made-up places).</li>
 *   <li>A failed tile is logged and skipped; the importer never throws, so it can never stop the app.</li>
 * </ul>
 */
@Service
public class NearbyRealPlaceImporter {

    private static final Logger log = LoggerFactory.getLogger(NearbyRealPlaceImporter.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    public static final double SOUTH = 23.65;
    public static final double WEST = 90.30;
    public static final double NORTH = 23.90;
    public static final double EAST = 90.50;
    static final int ROWS = 2;
    static final int COLS = 3;
    static final int QUERY_TIMEOUT_SECONDS = 60;
    static final long PAUSE_MS = 5_000;

    /** One part of the bounding box. */
    public record Tile(double south, double west, double north, double east) {}

    /** What one import did; byCategory counts the rows now in the table. */
    public record ImportResult(int tiles, int tilesFailed, int created, int updated, int skippedUnnamed,
                               Map<NearbyCategory, Long> byCategory) {
        public String summary() {
            return created + " new, " + updated + " updated, " + skippedUnnamed + " without a name skipped, "
                    + tilesFailed + " of " + tiles + " tiles failed";
        }
    }

    private final NearbyProperties props;
    private final NearbyRealPlaceRepository places;
    private final Supplier<Instant> clock;
    private final RestClient http;

    @Autowired
    public NearbyRealPlaceImporter(NearbyProperties props, NearbyRealPlaceRepository places) {
        this(props, places, Instant::now);
    }

    /** For tests: fixed clock. */
    public NearbyRealPlaceImporter(NearbyProperties props, NearbyRealPlaceRepository places, Supplier<Instant> clock) {
        this.props = props;
        this.places = places;
        this.clock = clock;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(QUERY_TIMEOUT_SECONDS + 15L)); // a whole tile takes longer
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /** The Greater Dhaka box split into ROWS x COLS tiles. */
    public static List<Tile> tiles() {
        List<Tile> out = new ArrayList<>();
        double dLat = (NORTH - SOUTH) / ROWS;
        double dLng = (EAST - WEST) / COLS;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                out.add(new Tile(round4(SOUTH + r * dLat), round4(WEST + c * dLng),
                        round4(SOUTH + (r + 1) * dLat), round4(WEST + (c + 1) * dLng)));
            }
        }
        return out;
    }

    /** Imports every tile. Never throws. */
    public ImportResult importGreaterDhaka() {
        List<Tile> tiles = tiles();
        int failed = 0;
        int created = 0;
        int updated = 0;
        int unnamed = 0;
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            if (i > 0) {
                pause(PAUSE_MS);
            }
            try {
                String query = OverpassService.boxQuery(t.south(), t.west(), t.north(), t.east(),
                        QUERY_TIMEOUT_SECONDS);
                List<NearbyPlaceItem> found = OverpassService.parse(JSON.readTree(fetch(query)));
                int[] counts = upsert(found);
                created += counts[0];
                updated += counts[1];
                unnamed += counts[2];
                log.info("Nearby real places: tile {}/{} gave {} places", i + 1, tiles.size(), found.size());
            } catch (Exception e) {
                failed++;
                log.warn("Nearby real places: tile {}/{} failed ({}), skipped", i + 1, tiles.size(),
                        e.getClass().getSimpleName());
            }
        }
        Map<NearbyCategory, Long> byCategory = new EnumMap<>(NearbyCategory.class);
        try {
            for (NearbyCategory c : NearbyCategory.values()) {
                byCategory.put(c, places.countByCategory(c));
            }
        } catch (RuntimeException e) {
            log.warn("Nearby real places: could not count rows ({})", e.getClass().getSimpleName());
        }
        ImportResult result = new ImportResult(tiles.size(), failed, created, updated, unnamed, byCategory);
        log.info("Nearby real places import: {}; rows by category {}", result.summary(), byCategory);
        return result;
    }

    /** Inserts or updates each named place by osm id. Returns {created, updated, skippedUnnamed}. */
    int[] upsert(List<NearbyPlaceItem> found) {
        int created = 0;
        int updated = 0;
        int unnamed = 0;
        Instant now = clock.get();
        for (NearbyPlaceItem item : found) {
            if (item.name() == null || item.name().isBlank() || OverpassService.UNNAMED.equals(item.name())) {
                unnamed++;
                continue;
            }
            NearbyRealPlace existing = places.findByOsmId(item.placeId()).orElse(null);
            boolean isNew = existing == null;
            NearbyRealPlace row;
            if (existing == null) {
                row = new NearbyRealPlace();
                row.setOsmId(item.placeId());
            } else if (same(existing, item)) {
                continue; // unchanged: counted as neither created nor updated
            } else {
                row = existing;
            }
            row.setName(item.name());
            row.setCategory(item.category());
            row.setLatitude(item.latitude());
            row.setLongitude(item.longitude());
            row.setAddress(item.address());
            row.setPhone(item.phone());
            row.setWebsite(item.websiteUrl());
            row.setOpeningHours(item.openingHours());
            row.setSource("OPENSTREETMAP");
            row.setFetchedAt(now);
            places.save(row);
            if (isNew) {
                created++;
            } else {
                updated++;
            }
        }
        return new int[] {created, updated, unnamed};
    }

    private static boolean same(NearbyRealPlace row, NearbyPlaceItem item) {
        return Objects.equals(row.getName(), item.name()) && row.getCategory() == item.category()
                && row.getLatitude() == item.latitude() && row.getLongitude() == item.longitude()
                && Objects.equals(row.getAddress(), item.address()) && Objects.equals(row.getPhone(), item.phone())
                && Objects.equals(row.getWebsite(), item.websiteUrl())
                && Objects.equals(row.getOpeningHours(), item.openingHours());
    }

    // ===== IMPORTANT: external call to OpenStreetMap =====
    /** POSTs one query to the configured Overpass URL. Overridden in tests (no network). */
    protected String fetch(String query) {
        String body = http.post()
                .uri(props.getOverpass().getUrl())
                .header("User-Agent", OverpassService.USER_AGENT)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8))
                .retrieve()
                .body(String.class);
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("empty response");
        }
        return body;
    }

    /** Waits between tiles. Overridden in tests. */
    protected void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static double round4(double v) {
        return Math.round(v * 10_000.0) / 10_000.0;
    }
}
