package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.config.NearbyProperties;
import com.pettis.dto.NearbyDtos.NearbyFavoriteRequest;
import com.pettis.dto.NearbyDtos.NearbyFavoriteResponse;
import com.pettis.dto.NearbyDtos.NearbyPlaceItem;
import com.pettis.dto.NearbyDtos.NearbySearchResponse;
import com.pettis.exception.ApiException;
import com.pettis.exception.NearbyFieldException;
import com.pettis.model.NearbyCategory;
import com.pettis.model.NearbySamplePlace;
import com.pettis.model.NearbySavedPlace;
import com.pettis.model.User;
import com.pettis.repository.NearbySamplePlaceRepository;
import com.pettis.repository.NearbySavedPlaceRepository;
import com.pettis.service.GooglePlacesService;
import com.pettis.service.GooglePlacesService.PlacesException;
import com.pettis.service.NearbyPlaceService;
import com.pettis.service.NearbyRateLimiter;
import com.pettis.service.NearbySampleData;
import com.pettis.service.NearbySampleSeeder;
import com.pettis.service.OverpassService;
import com.pettis.service.OverpassService.OverpassException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Nearby Services Map (Module 2, Anik) unit tests - plain JUnit, no Spring context, no database. Repositories are
 * in-memory fakes; Google Places tests talk only to a fake server on a random local port. Nothing reaches Google.
 */
class NearbyUnitTests {

    /** Obviously fake key; tests check it never shows up in a URL or a message. */
    private static final String FAKE_KEY = "AIza-FAKE-nearby-key-0000";
    private static final ObjectMapper JSON = new ObjectMapper();
    /** Central Dhaka, where the sample directory lives. */
    private static final double LAT = 23.8103;
    private static final double LNG = 90.4125;

    private static final String NORMAL_RESPONSE = """
            {"places":[
              {"id":"ChIJ_vet_1","displayName":{"text":"Happy Paws Vet","languageCode":"en"},
               "formattedAddress":"1 Test Road, Dhaka","location":{"latitude":23.811,"longitude":90.413},
               "rating":4.6,"userRatingCount":120,"googleMapsUri":"https://maps.google.com/?cid=1",
               "websiteUri":"https://happypaws.example","nationalPhoneNumber":"01700-000000",
               "currentOpeningHours":{"openNow":true}},
              {"id":"ChIJ_vet_2","displayName":{"text":"Far Vet"},
               "location":{"latitude":23.9,"longitude":90.5},"rating":3.9,"userRatingCount":8,
               "websiteUri":"javascript:alert(1)","currentOpeningHours":{"openNow":false}}
            ]}""";

    // ---------- Places response parsing ----------

    @Test
    void parseReadsANormalResponse() throws Exception {
        List<NearbyPlaceItem> items = GooglePlacesService.parse(JSON.readTree(NORMAL_RESPONSE), NearbyCategory.VET_CLINIC);

        assertEquals(2, items.size());
        NearbyPlaceItem first = items.get(0);
        assertEquals("ChIJ_vet_1", first.placeId());
        assertEquals("Happy Paws Vet", first.name());
        assertEquals(NearbyCategory.VET_CLINIC, first.category());
        assertEquals("1 Test Road, Dhaka", first.address());
        assertEquals(23.811, first.latitude());
        assertEquals(90.413, first.longitude());
        assertEquals(4.6, first.rating());
        assertEquals(120, first.ratingCount());
        assertEquals(Boolean.TRUE, first.openNow());
        assertEquals("01700-000000", first.phone());
        assertEquals("https://happypaws.example", first.websiteUrl());
        assertEquals("https://maps.google.com/?cid=1", first.mapsUrl());
        assertEquals("google", first.source());
        assertNull(first.distanceKm());

        assertEquals(Boolean.FALSE, items.get(1).openNow());
        assertNull(items.get(1).websiteUrl(), "javascript: links are dropped");
        assertEquals(NearbyCategory.OTHER, GooglePlacesService.parse(JSON.readTree(NORMAL_RESPONSE)).get(0).category());
    }

    @Test
    void parseHandlesMissingFields() throws Exception {
        JsonNode json = JSON.readTree("""
                {"places":[
                  {"id":"ChIJ_bare"},
                  {"displayName":{"text":"No id, skipped"}},
                  {"id":"bad id <script>","displayName":{"text":"Invalid id, skipped"}},
                  {"id":"ChIJ_partial","displayName":{},"location":{"latitude":"x"},"rating":null,
                   "currentOpeningHours":{}}
                ]}""");
        List<NearbyPlaceItem> items = GooglePlacesService.parse(json, NearbyCategory.PET_STORE);

        assertEquals(2, items.size());
        NearbyPlaceItem bare = items.get(0);
        assertEquals("ChIJ_bare", bare.placeId());
        assertEquals("Unnamed place", bare.name());
        assertNull(bare.address());
        assertNull(bare.latitude());
        assertNull(bare.longitude());
        assertNull(bare.rating());
        assertNull(bare.ratingCount());
        assertNull(bare.openNow());
        assertNull(bare.phone());
        assertNull(bare.websiteUrl());
        assertNull(bare.mapsUrl());
        assertNull(items.get(1).latitude());
        assertNull(items.get(1).openNow());
    }

    @Test
    void parseHandlesEmptyResponses() throws Exception {
        assertTrue(GooglePlacesService.parse(JSON.readTree("{}")).isEmpty());
        assertTrue(GooglePlacesService.parse(JSON.readTree("{\"places\":[]}")).isEmpty());
        assertTrue(GooglePlacesService.parse(JSON.readTree("{\"places\":\"oops\"}")).isEmpty());
        assertTrue(GooglePlacesService.parse(null).isEmpty());
    }

    // ---------- Distance ----------

    @Test
    void haversineDistance() {
        assertEquals(0.0, NearbyPlaceService.haversineKm(LAT, LNG, LAT, LNG), 1e-9);
        // One degree of latitude is about 111.2 km
        assertEquals(111.2, NearbyPlaceService.haversineKm(0, 0, 1, 0), 0.1);
        // Dhanmondi to Gulshan, roughly 6 km
        double d = NearbyPlaceService.haversineKm(23.7465, 90.3760, 23.7925, 90.4078);
        assertTrue(d > 5.5 && d < 6.5, "got " + d);
        assertEquals(d, NearbyPlaceService.haversineKm(23.7925, 90.4078, 23.7465, 90.3760), 1e-9);
    }

    // ---------- Sample fallback ----------

    @Test
    void sampleFallbackWhenNoKeyIsSet() {
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now));

        NearbySearchResponse r = f.service.search(LAT, LNG, 30.0, null, null, null, null, null);

        assertEquals("SAMPLE", r.source());
        assertFalse(r.placesConfigured());
        assertNotNull(r.notice());
        assertTrue(r.notice().toLowerCase().contains("sample data"));
        assertEquals(NearbySampleData.ENTRIES.size(), r.places().size());
        assertTrue(r.places().stream().allMatch(p -> "sample".equals(p.source())));
        assertTrue(r.places().stream().allMatch(p -> p.placeId().startsWith("sample-")));
        assertTrue(r.places().stream().allMatch(p -> p.distanceKm() != null));
    }

    @Test
    void sampleFallbackWhenGoogleFails() {
        AtomicInteger calls = new AtomicInteger();
        GooglePlacesService failing = new GooglePlacesService(props(FAKE_KEY), Instant::now) {
            @Override
            public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory c, String q) {
                calls.incrementAndGet();
                throw new PlacesException("Google Places quota exceeded");
            }
        };
        Fixture f = new Fixture(failing);

        NearbySearchResponse r = f.service.search(LAT, LNG, 30.0, "VET_CLINIC", null, null, null, null);

        assertEquals(1, calls.get());
        assertEquals("SAMPLE", r.source());
        assertTrue(r.placesConfigured());
        assertTrue(r.notice().contains("Live data unavailable"));
        assertTrue(r.notice().contains("quota"));
        assertFalse(r.notice().contains(FAKE_KEY));
        assertEquals(3, r.places().size());
        assertTrue(r.places().stream().allMatch(p -> p.category() == NearbyCategory.VET_CLINIC));
    }

    @Test
    void googleResultsAreUsedWhenTheCallWorks() throws Exception {
        List<NearbyPlaceItem> live = GooglePlacesService.parse(JSON.readTree(NORMAL_RESPONSE), NearbyCategory.VET_CLINIC);
        GooglePlacesService ok = new GooglePlacesService(props(FAKE_KEY), Instant::now) {
            @Override
            public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory c, String q) {
                return live;
            }
        };
        NearbySearchResponse r = new Fixture(ok).service.search(LAT, LNG, 5.0, "vet_clinic", null, null, null, null);

        assertEquals("GOOGLE", r.source());
        assertNull(r.notice());
        assertEquals(1, r.places().size(), "Far Vet is outside the 5 km radius");
        assertEquals("ChIJ_vet_1", r.places().get(0).placeId());
        assertTrue(r.places().get(0).distanceKm() < 1);
    }

    // ---------- Filters and sorting ----------

    @Test
    void categoryRadiusAndTextFilters() {
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now));

        NearbySearchResponse stores = f.service.search(LAT, LNG, 30.0, "PET_STORE", null, null, null, null);
        assertEquals(3, stores.places().size());
        assertTrue(stores.places().stream().allMatch(p -> p.category() == NearbyCategory.PET_STORE));

        NearbySearchResponse near = f.service.search(23.7465, 90.3760, 1.0, null, null, null, null, null);
        assertEquals(1, near.places().size(), "only the Dhanmondi clinic is within 1 km of Dhanmondi");
        assertEquals("Sample Vet Clinic 1 (demo data)", near.places().get(0).name());

        NearbySearchResponse all = f.service.search(LAT, LNG, 30.0, null, null, null, null, null);
        NearbySearchResponse fiveKm = f.service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertTrue(fiveKm.places().size() < all.places().size());
        assertTrue(fiveKm.places().stream().allMatch(p -> p.distanceKm() <= 5.0));

        NearbySearchResponse text = f.service.search(LAT, LNG, 30.0, null, "grooming", null, null, null);
        assertEquals(2, text.places().size());
        NearbySearchResponse byArea = f.service.search(LAT, LNG, 30.0, null, "uttara", null, null, null);
        assertEquals(1, byArea.places().size());

        NearbySearchResponse rated = f.service.search(LAT, LNG, 30.0, null, null, null, 4.0, null);
        assertTrue(rated.places().isEmpty(), "sample places have no ratings");
        assertTrue(rated.notice().contains("no ratings"));
    }

    @Test
    void openNowUsesSampleHours() {
        // 03:00 in Dhaka: only the two 24-hour hospitals are open
        Instant threeAm = Instant.parse("2026-01-01T21:00:00Z");
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now), () -> threeAm);
        NearbySearchResponse r = f.service.search(LAT, LNG, 30.0, null, null, true, null, null);
        assertEquals(2, r.places().size());
        assertTrue(r.places().stream().allMatch(p -> p.category() == NearbyCategory.PET_HOSPITAL));
    }

    @Test
    void sortOrders() {
        List<NearbyPlaceItem> items = List.of(
                item("a", "Charlie", 23.82, 90.41, 4.0),
                item("b", "alpha", 23.85, 90.41, 4.9),
                item("c", "Bravo", LAT, LNG, null),
                item("d", "Delta", null, null, 3.0));

        List<String> byDistance = ids(NearbyPlaceService.filterAndSort(items, LAT, LNG, 30, false, 0, "distance"));
        assertEquals(List.of("c", "a", "b", "d"), byDistance, "nearest first, no location last");
        assertEquals(List.of("b", "a", "d", "c"), ids(NearbyPlaceService.filterAndSort(items, LAT, LNG, 30, false, 0, "rating")), "best first, unrated last");
        assertEquals(List.of("b", "c", "a", "d"), ids(NearbyPlaceService.filterAndSort(items, LAT, LNG, 30, false, 0, "name")), "case-insensitive A-Z");
    }

    // ---------- Validation ----------

    @Test
    void coordinateAndRadiusValidation() {
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now));

        NearbyFieldException lat = assertThrows(NearbyFieldException.class,
                () -> f.service.search(91.0, LNG, 5.0, null, null, null, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, lat.getStatus());
        assertTrue(lat.getFieldErrors().containsKey("lat"));

        NearbyFieldException lng = assertThrows(NearbyFieldException.class,
                () -> f.service.search(LAT, -181.0, 5.0, null, null, null, null, null));
        assertTrue(lng.getFieldErrors().containsKey("lng"));

        NearbyFieldException missing = assertThrows(NearbyFieldException.class,
                () -> f.service.search(null, null, 5.0, null, null, null, null, null));
        assertEquals(2, missing.getFieldErrors().size());

        NearbyFieldException small = assertThrows(NearbyFieldException.class,
                () -> f.service.search(LAT, LNG, 0.5, null, null, null, null, null));
        assertEquals("Radius must be between 1 and 30 km", small.getFieldErrors().get("radiusKm"));
        assertThrows(NearbyFieldException.class, () -> f.service.search(LAT, LNG, 31.0, null, null, null, null, null));

        NearbyFieldException other = assertThrows(NearbyFieldException.class,
                () -> f.service.search(LAT, LNG, 5.0, "SPACESHIP", "x".repeat(101), null, 6.0, "price"));
        assertTrue(other.getFieldErrors().keySet().containsAll(List.of("category", "q", "minRating", "sort")));

        // Edges are allowed; no radius means the default
        assertEquals(5.0, f.service.search(LAT, LNG, null, null, null, null, null, null).radiusKm());
        f.service.search(90.0, 180.0, 1.0, "all", null, null, null, "NAME");
        f.service.search(-90.0, -180.0, 30.0, null, null, null, null, null);
    }

    // ---------- Google cache, request shape and errors ----------

    @Test
    void cacheReturnsTheStoredValueWithinTheWindow() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        AtomicReference<String> seenKey = new AtomicReference<>();
        AtomicReference<String> seenMask = new AtomicReference<>();
        AtomicReference<String> seenUri = new AtomicReference<>();
        AtomicReference<String> seenBody = new AtomicReference<>();
        HttpServer server = fakeServer(200, NORMAL_RESPONSE, hits, seenKey, seenMask, seenUri, seenBody);
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-06-01T10:00:00Z"));
        try {
            NearbyProperties p = props(FAKE_KEY);
            p.setPlacesBaseUrl(baseUrl(server));
            GooglePlacesService google = new GooglePlacesService(p, now::get);

            List<NearbyPlaceItem> first = google.search(LAT, LNG, 5, NearbyCategory.VET_CLINIC, null);
            assertEquals(1, hits.get());
            assertEquals(FAKE_KEY, seenKey.get(), "key goes in the X-Goog-Api-Key header");
            assertFalse(seenUri.get().contains(FAKE_KEY), "key is never in the URL");
            assertTrue(seenUri.get().endsWith("/places:searchNearby"));
            assertTrue(seenMask.get().contains("places.currentOpeningHours"));
            JsonNode body = JSON.readTree(seenBody.get());
            assertEquals("veterinary_care", body.path("includedTypes").get(0).asText());
            assertEquals("DISTANCE", body.path("rankPreference").asText());
            assertEquals(5000.0, body.path("locationRestriction").path("circle").path("radius").asDouble());

            // Same rounded point, category and radius within 30 minutes: served from the cache
            now.set(now.get().plus(Duration.ofMinutes(29)));
            List<NearbyPlaceItem> again = google.search(LAT + 0.0001, LNG, 5, NearbyCategory.VET_CLINIC, null);
            assertEquals(1, hits.get());
            assertEquals(first, again);

            // Window over: Google is asked again
            now.set(now.get().plus(Duration.ofMinutes(2)));
            google.search(LAT, LNG, 5, NearbyCategory.VET_CLINIC, null);
            assertEquals(2, hits.get());

            // Text categories use searchText with a location bias
            google.search(LAT, LNG, 5, NearbyCategory.GROOMING, null);
            assertTrue(seenUri.get().endsWith("/places:searchText"));
            JsonNode text = JSON.readTree(seenBody.get());
            assertEquals("pet grooming", text.path("textQuery").asText());
            assertTrue(text.path("locationBias").path("circle").has("center"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void googleErrorsBecomeReadablePlacesExceptionsWithoutTheKey() throws Exception {
        for (int status : new int[] {403, 429, 500}) {
            HttpServer server = fakeServer(status, "{\"error\":{\"message\":\"key " + FAKE_KEY + " bad\"}}",
                    new AtomicInteger(), new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>(),
                    new AtomicReference<>());
            try {
                NearbyProperties p = props(FAKE_KEY);
                p.setPlacesBaseUrl(baseUrl(server));
                GooglePlacesService google = new GooglePlacesService(p, Instant::now);
                PlacesException e = assertThrows(PlacesException.class,
                        () -> google.search(LAT, LNG, 5, NearbyCategory.PET_STORE, null));
                assertFalse(e.getMessage().contains(FAKE_KEY));
                assertEquals(GooglePlacesService.messageForStatus(status), e.getMessage());

                // Through NearbyPlaceService it is sample data and a notice, never an exception
                NearbySearchResponse r = new Fixture(google).service.search(LAT, LNG, 5.0, null, null, null, null, null);
                assertEquals("SAMPLE", r.source());
                assertFalse(r.notice().contains(FAKE_KEY));
            } finally {
                server.stop(0);
            }
        }
        assertTrue(GooglePlacesService.messageForStatus(429).contains("quota"));

        // Nothing listening: a network error, also a PlacesException
        NearbyProperties p = props(FAKE_KEY);
        p.setPlacesBaseUrl("http://127.0.0.1:1");
        assertThrows(PlacesException.class,
                () -> new GooglePlacesService(p, Instant::now).search(LAT, LNG, 5, NearbyCategory.PET_STORE, null));
    }

    // ---------- Favorites ----------

    @Test
    void favoritesAreIdempotentAndScopedToTheUser() {
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now));
        String sampleId = "sample-1";

        NearbyFavoriteResponse a1 = f.service.addFavorite(f.alice,
                new NearbyFavoriteRequest(sampleId, "Sample Vet Clinic 1 (demo data)", NearbyCategory.VET_CLINIC));
        NearbyFavoriteResponse a2 = f.service.addFavorite(f.alice,
                new NearbyFavoriteRequest(sampleId, "Renamed", NearbyCategory.VET_CLINIC));
        assertEquals(1, f.saved.size(), "saving twice keeps one row");
        assertEquals(a1.placeId(), a2.placeId());
        assertEquals("Sample Vet Clinic 1 (demo data)", a2.name());

        // A Google place while Google is not configured: kept with its saved name, details unavailable
        f.service.addFavorite(f.alice, new NearbyFavoriteRequest("ChIJ_saved", "My vet", NearbyCategory.VET_CLINIC));

        List<NearbyFavoriteResponse> alice = f.service.favorites(f.alice, LAT, LNG);
        assertEquals(2, alice.size());
        NearbyFavoriteResponse google = alice.stream().filter(x -> x.placeId().equals("ChIJ_saved")).findFirst().orElseThrow();
        assertFalse(google.detailsAvailable());
        assertNull(google.place());
        assertEquals("My vet", google.name());
        NearbyFavoriteResponse sample = alice.stream().filter(x -> x.placeId().equals(sampleId)).findFirst().orElseThrow();
        assertTrue(sample.detailsAvailable());
        assertNotNull(sample.place().distanceKm());

        assertTrue(f.service.favorites(f.bob, null, null).isEmpty(), "Bob does not see Alice's favorites");
        f.service.removeFavorite(f.bob, sampleId); // not Bob's: nothing happens
        assertEquals(2, f.saved.size());

        f.service.removeFavorite(f.alice, sampleId);
        f.service.removeFavorite(f.alice, sampleId); // idempotent
        assertEquals(1, f.service.favorites(f.alice, null, null).size());

        ApiException unknown = assertThrows(ApiException.class, () -> f.service.addFavorite(f.alice,
                new NearbyFavoriteRequest("sample-999", "Nope", NearbyCategory.OTHER)));
        assertEquals(HttpStatus.NOT_FOUND, unknown.getStatus());
        assertThrows(NearbyFieldException.class, () -> f.service.removeFavorite(f.alice, "../etc"));
    }

    @Test
    void favoritesSurviveGoogleBeingDown() {
        AtomicInteger detailCalls = new AtomicInteger();
        GooglePlacesService down = new GooglePlacesService(props(FAKE_KEY), Instant::now) {
            @Override
            public NearbyPlaceItem details(String placeId, NearbyCategory category) {
                detailCalls.incrementAndGet();
                throw new PlacesException("Google Places did not respond in time");
            }
        };
        Fixture f = new Fixture(down);
        f.service.addFavorite(f.alice, new NearbyFavoriteRequest("ChIJ_one", "One", NearbyCategory.VET_CLINIC));
        f.service.addFavorite(f.alice, new NearbyFavoriteRequest("ChIJ_two", "Two", NearbyCategory.PET_STORE));
        f.service.addFavorite(f.alice, new NearbyFavoriteRequest("sample-2", "Sample 2", NearbyCategory.VET_CLINIC));

        List<NearbyFavoriteResponse> list = f.service.favorites(f.alice, null, null);
        assertEquals(3, list.size());
        assertEquals(1, detailCalls.get(), "after one failure Google is not asked again in the same request");
        assertEquals(2, list.stream().filter(x -> !x.detailsAvailable()).count());
        assertTrue(list.stream().anyMatch(x -> x.placeId().equals("sample-2") && x.detailsAvailable()));

        ApiException details = assertThrows(ApiException.class, () -> f.service.details(f.alice, "ChIJ_one"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, details.getStatus());
        assertEquals("sample-2", f.service.details(f.alice, "sample-2").placeId());
    }

    // ---------- Rate limit ----------

    @Test
    void rateLimiterReturns429AfterTheLimit() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-06-01T10:00:00Z"));
        NearbyRateLimiter limiter = new NearbyRateLimiter(now::get, NearbyRateLimiter.PER_MINUTE);
        for (int i = 0; i < NearbyRateLimiter.PER_MINUTE; i++) {
            limiter.check(1L);
        }
        ApiException e = assertThrows(ApiException.class, () -> limiter.check(1L));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals(NearbyRateLimiter.TOO_MANY, e.getMessage());

        limiter.check(2L); // another user is not affected

        now.set(now.get().plus(Duration.ofSeconds(61)));
        limiter.check(1L); // the window moved on
    }

    // ---------- Seeder ----------

    @Test
    void sampleDataIsClearlyFictional() {
        assertTrue(NearbySampleData.ENTRIES.size() >= 10);
        for (NearbySampleData.Entry e : NearbySampleData.ENTRIES) {
            assertTrue(e.name().contains("(demo data)"), e.name());
            assertTrue(e.phone() == null || e.phone().startsWith("+000"), e.name());
        }
        for (NearbyCategory c : NearbyCategory.values()) {
            assertTrue(NearbySampleData.ENTRIES.stream().anyMatch(e -> e.category() == c), c.name());
        }
        assertEquals(NearbySampleData.ENTRIES.size(), NearbySampleSeeder.build().size());
    }

    // ---------- OpenStreetMap (Overpass) ----------

    /** A hard-coded Overpass answer around central Dhaka: nothing here comes from the network. */
    private static final String OVERPASS_RESPONSE = """
            {"version":0.6,"generator":"Overpass API","elements":[
              {"type":"node","id":1001,"lat":23.8110,"lon":90.4130,
               "tags":{"amenity":"veterinary","name":"Real Paws Vet","addr:housenumber":"12","addr:street":"Road 5",
                       "addr:city":"Dhaka","addr:postcode":"1212","phone":"+880 1700-000001;+880 1700-000002",
                       "website":"www.realpaws.example","opening_hours":"Sa-Th 09:00-21:00"}},
              {"type":"way","id":2002,"center":{"lat":23.8200,"lon":90.4200},
               "tags":{"shop":"pet","name":"Corner Pet Shop","contact:website":"https://petshop.example",
                       "addr:full":"House 7, Gulshan Avenue, Dhaka"}},
              {"type":"node","id":3003,"lat":23.8050,"lon":90.4100,"tags":{"shop":"pet_grooming"}},
              {"type":"node","id":4004,"lat":23.8300,"lon":90.4000,
               "tags":{"amenity":"animal_shelter","name":"City Shelter","website":"javascript:alert(1)"}},
              {"type":"node","id":5005,"lat":23.8000,"lon":90.4000,"tags":{"shop":"animal_feed","name":"Feed Store"}},
              {"type":"way","id":6006,"tags":{"shop":"pet","name":"No centre, skipped"}},
              {"type":"node","id":7007,"lat":24.5000,"lon":90.4000,"tags":{"amenity":"veterinary","name":"Far Vet"}},
              {"type":"node","lat":23.81,"lon":90.41,"tags":{"amenity":"veterinary","name":"No id, skipped"}},
              {"type":"node","id":1001,"lat":23.8110,"lon":90.4130,"tags":{"amenity":"veterinary","name":"Duplicate"}}
            ]}""";

    private static final String OSM_BANNER =
            "Showing real places from OpenStreetMap (community data, may be incomplete, no ratings)";

    @Test
    void overpassMapsElementsToPlaces() throws Exception {
        List<NearbyPlaceItem> items = OverpassService.parse(JSON.readTree(OVERPASS_RESPONSE));

        assertEquals(List.of("osm-node-1001", "osm-way-2002", "osm-node-3003", "osm-node-4004", "osm-node-5005",
                "osm-node-7007"), ids(items), "no id, no location and duplicates are skipped");

        NearbyPlaceItem vet = items.get(0);
        assertEquals("Real Paws Vet", vet.name());
        assertEquals(NearbyCategory.VET_CLINIC, vet.category());
        assertEquals(23.811, vet.latitude());
        assertEquals(90.413, vet.longitude());
        assertEquals("12 Road 5, Dhaka 1212", vet.address());
        assertEquals("+880 1700-000001", vet.phone(), "first of several numbers");
        assertEquals("https://www.realpaws.example", vet.websiteUrl());
        assertEquals("Sa-Th 09:00-21:00", vet.openingHours());
        assertEquals("https://www.openstreetmap.org/node/1001", vet.mapsUrl());
        assertEquals("openstreetmap", vet.source());
        assertNull(vet.rating(), "OpenStreetMap has no ratings; never invented");
        assertNull(vet.ratingCount());
        assertNull(vet.openNow(), "open now is never guessed from the hours text");
        assertNull(vet.distanceKm());

        NearbyPlaceItem shop = items.get(1);
        assertEquals(NearbyCategory.PET_STORE, shop.category());
        assertEquals(23.82, shop.latitude(), "ways use their centre");
        assertEquals(90.42, shop.longitude());
        assertEquals("House 7, Gulshan Avenue, Dhaka", shop.address());
        assertEquals("https://petshop.example", shop.websiteUrl());
        assertNull(shop.phone());
        assertNull(shop.openingHours());

        NearbyPlaceItem groomer = items.get(2);
        assertEquals(OverpassService.UNNAMED, groomer.name());
        assertEquals(NearbyCategory.GROOMING, groomer.category());
        assertNull(groomer.address());

        assertEquals(NearbyCategory.TRAINING_BOARDING, items.get(3).category());
        assertNull(items.get(3).websiteUrl(), "javascript: links are dropped");
        assertEquals(NearbyCategory.OTHER, items.get(4).category());
        assertTrue(items.stream().allMatch(p -> p.placeId().matches(
                com.pettis.dto.NearbyDtos.PLACE_ID_REGEX)), "osm ids are valid place ids (they can be saved)");

        assertTrue(OverpassService.parse(JSON.readTree("{}")).isEmpty());
        assertTrue(OverpassService.parse(JSON.readTree("{\"elements\":\"oops\"}")).isEmpty());
        assertTrue(OverpassService.parse(null).isEmpty());
    }

    @Test
    void overpassSearchFiltersByRadiusAndCategoryNearestFirst() {
        FakeOverpass osm = new FakeOverpass(NearbyUnitTests::overpassAnswer, Instant::now);

        List<NearbyPlaceItem> all = osm.search(LAT, LNG, 5, null);
        assertEquals(5, all.size(), "Far Vet (about 77 km away) is outside the radius");
        assertEquals("osm-node-1001", all.get(0).placeId());
        for (int i = 1; i < all.size(); i++) {
            assertTrue(all.get(i - 1).distanceKm() <= all.get(i).distanceKm(), "nearest first");
        }
        assertTrue(all.stream().allMatch(p -> p.distanceKm() != null && p.distanceKm() <= 5));

        // Query shape: nodes and ways, every pet tag, around the rounded point, with way centres
        String q = osm.queries.get(0);
        assertTrue(q.startsWith("[out:json][timeout:8];"));
        assertTrue(q.contains("node[\"amenity\"=\"veterinary\"](around:5200,23.810000,90.41"));
        assertTrue(q.contains("way[\"shop\"=\"pet\"](around:5200,23.810000,90.41"));
        assertTrue(q.contains("\"shop\"=\"pet_grooming\"") && q.contains("\"amenity\"=\"animal_boarding\"")
                && q.contains("\"amenity\"=\"animal_shelter\"") && q.contains("\"amenity\"=\"animal_training\""));
        assertTrue(q.endsWith("out tags center 150;"));

        List<NearbyPlaceItem> stores = osm.search(LAT, LNG, 5, NearbyCategory.PET_STORE);
        assertEquals(List.of("osm-way-2002"), ids(stores));
        assertFalse(osm.queries.get(1).contains("veterinary"), "only the category's tags are asked for");

        // Pet hospitals have no OpenStreetMap tag: empty, and no request is made
        int before = osm.queries.size();
        assertTrue(osm.search(LAT, LNG, 5, NearbyCategory.PET_HOSPITAL).isEmpty());
        assertEquals(before, osm.queries.size());
    }

    @Test
    void overpassCacheKeepsIdenticalQueriesForFiveMinutes() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-06-01T10:00:00Z"));
        FakeOverpass osm = new FakeOverpass(NearbyUnitTests::overpassAnswer, now::get);

        List<NearbyPlaceItem> first = osm.search(LAT, LNG, 5, null);
        assertEquals(1, osm.queries.size());

        // Same rounded point, radius and category within 5 minutes: from the cache
        now.set(now.get().plus(Duration.ofMinutes(4)));
        List<NearbyPlaceItem> again = osm.search(LAT + 0.0001, LNG, 5, null);
        assertEquals(1, osm.queries.size());
        assertEquals(ids(first), ids(again));

        // A different radius or category is a different query
        osm.search(LAT, LNG, 10, null);
        osm.search(LAT, LNG, 5, NearbyCategory.VET_CLINIC);
        assertEquals(3, osm.queries.size());

        // After 5 minutes Overpass is asked again
        now.set(now.get().plus(Duration.ofMinutes(2)));
        osm.search(LAT, LNG, 5, null);
        assertEquals(4, osm.queries.size());

        // Failures are not cached: the next search tries again
        AtomicInteger calls = new AtomicInteger();
        FakeOverpass flaky = new FakeOverpass(query -> {
            if (calls.incrementAndGet() == 1) {
                throw new OverpassException("OpenStreetMap (Overpass) did not respond in time");
            }
            return overpassAnswer(query);
        }, now::get);
        assertThrows(OverpassException.class, () -> flaky.search(LAT, LNG, 5, null));
        assertEquals(5, flaky.search(LAT, LNG, 5, null).size());
        assertEquals(2, calls.get());
    }

    @Test
    void providerOrderIsGoogleThenOpenStreetMapThenSample() throws Exception {
        List<NearbyPlaceItem> live = GooglePlacesService.parse(JSON.readTree(NORMAL_RESPONSE), NearbyCategory.VET_CLINIC);
        GooglePlacesService googleOk = new GooglePlacesService(props(FAKE_KEY), Instant::now) {
            @Override
            public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory c, String q) {
                return live;
            }
        };
        GooglePlacesService googleDown = new GooglePlacesService(props(FAKE_KEY), Instant::now) {
            @Override
            public List<NearbyPlaceItem> search(double lat, double lng, double radiusKm, NearbyCategory c, String q) {
                throw new PlacesException("Google Places quota exceeded");
            }
        };
        GooglePlacesService noKey = new GooglePlacesService(props(""), Instant::now);
        FakeOverpass osm = new FakeOverpass(NearbyUnitTests::overpassAnswer, Instant::now);
        FakeOverpass osmDown = new FakeOverpass(query -> {
            throw new OverpassException("OpenStreetMap (Overpass) did not respond in time");
        }, Instant::now);

        // 1. Google works: Google answers and Overpass is never asked
        NearbySearchResponse r = new Fixture(googleOk, osm).service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("GOOGLE", r.source());
        assertNull(r.notice());
        assertTrue(osm.queries.isEmpty());

        // 2. No Google key: OpenStreetMap, with its banner
        Fixture noKeyOsm = new Fixture(noKey, osm);
        r = noKeyOsm.service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("OPENSTREETMAP", r.source());
        assertTrue(r.notice().startsWith(OSM_BANNER));
        assertEquals(5, r.places().size());
        assertTrue(r.places().stream().allMatch(p -> "openstreetmap".equals(p.source()) && p.rating() == null));

        // Minimum rating is skipped (not "hide everything"); rating sort falls back to nearest
        r = noKeyOsm.service.search(LAT, LNG, 5.0, null, null, null, 4.0, "rating");
        assertEquals(5, r.places().size());
        assertEquals("osm-node-1001", r.places().get(0).placeId());
        assertTrue(r.notice().contains("minimum rating filter is not applied"));

        // Free text matches the name or the address
        r = noKeyOsm.service.search(LAT, LNG, 5.0, null, "gulshan", null, null, null);
        assertEquals(List.of("osm-way-2002"), ids(r.places()));

        // 3. Google fails: OpenStreetMap, and the notice says why (never the key)
        r = new Fixture(googleDown, osm).service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("OPENSTREETMAP", r.source());
        assertTrue(r.notice().startsWith(OSM_BANNER));
        assertTrue(r.notice().contains("quota"));
        assertFalse(r.notice().contains(FAKE_KEY));

        // 4. Google and Overpass both fail: sample data, never an exception
        r = new Fixture(googleDown, osmDown).service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("SAMPLE", r.source());
        assertTrue(r.notice().contains("Live data unavailable"));
        assertTrue(r.notice().contains("quota") && r.notice().contains("did not respond"));
        assertTrue(r.places().stream().allMatch(p -> p.placeId().startsWith("sample-")));

        // 5. No key and Overpass fails: sample data with the Overpass problem
        r = new Fixture(noKey, osmDown).service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("SAMPLE", r.source());
        assertTrue(r.notice().contains("did not respond"));

        // 6. No key and Overpass turned off: the original sample notice
        r = new Fixture(noKey).service.search(LAT, LNG, 5.0, null, null, null, null, null);
        assertEquals("SAMPLE", r.source());
        assertTrue(r.notice().contains("sample data"));
    }

    @Test
    void overpassRequestShapeErrorsAndTimeouts() throws Exception {
        // Request shape against a fake local server: POST form "data=<QL>" with the project User-Agent
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> agent = new AtomicReference<>();
        AtomicReference<String> type = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer ok = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        ok.createContext("/api/interpreter", exchange -> {
            method.set(exchange.getRequestMethod());
            agent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            type.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = OVERPASS_RESPONSE.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        ok.start();
        try {
            OverpassService osm = new OverpassService(overpassProps(
                    "http://127.0.0.1:" + ok.getAddress().getPort() + "/api/interpreter"), Instant::now);
            assertEquals(5, osm.search(LAT, LNG, 5, null).size());
            assertEquals("POST", method.get());
            assertEquals(OverpassService.USER_AGENT, agent.get());
            assertTrue(type.get().startsWith("application/x-www-form-urlencoded"));
            String query = java.net.URLDecoder.decode(body.get().substring("data=".length()), StandardCharsets.UTF_8);
            assertTrue(body.get().startsWith("data=") && query.startsWith("[out:json]"));
        } finally {
            ok.stop(0);
        }

        // HTTP errors become readable OverpassExceptions, and the search falls back to sample data
        for (int status : new int[] {429, 504}) {
            HttpServer server = fakeServer(status, "<html>busy</html>", new AtomicInteger(), new AtomicReference<>(),
                    new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
            try {
                OverpassService osm = new OverpassService(overpassProps(baseUrl(server) + "/interpreter"), Instant::now);
                OverpassException e = assertThrows(OverpassException.class, () -> osm.search(LAT, LNG, 5, null));
                assertEquals(OverpassService.messageForStatus(status), e.getMessage());

                NearbySearchResponse r = new Fixture(new GooglePlacesService(props(""), Instant::now), osm)
                        .service.search(LAT, LNG, 5.0, null, null, null, null, null);
                assertEquals("SAMPLE", r.source());
                assertTrue(r.notice().contains(OverpassService.messageForStatus(status)));
            } finally {
                server.stop(0);
            }
        }

        // 200 with something that is not JSON
        HttpServer garbage = fakeServer(200, "<html>not json</html>", new AtomicInteger(), new AtomicReference<>(),
                new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
        try {
            OverpassService osm = new OverpassService(overpassProps(baseUrl(garbage) + "/interpreter"), Instant::now);
            assertThrows(OverpassException.class, () -> osm.search(LAT, LNG, 5, null));
        } finally {
            garbage.stop(0);
        }

        // Nothing listening: a network error, also an OverpassException
        OverpassService nowhere = new OverpassService(overpassProps("http://127.0.0.1:1/api/interpreter"), Instant::now);
        assertThrows(OverpassException.class, () -> nowhere.search(LAT, LNG, 5, null));
    }

    @Test
    void openStreetMapPlacesCanBeSavedAndListed() {
        FakeOverpass osm = new FakeOverpass(NearbyUnitTests::overpassAnswer, Instant::now);
        Fixture f = new Fixture(new GooglePlacesService(props(""), Instant::now), osm);

        f.service.addFavorite(f.alice,
                new NearbyFavoriteRequest("osm-node-1001", "Real Paws Vet", NearbyCategory.VET_CLINIC));
        f.service.addFavorite(f.alice, new NearbyFavoriteRequest("osm-node-1001", "Again", NearbyCategory.VET_CLINIC));
        assertEquals(1, f.saved.size(), "saving twice keeps one row");

        List<NearbyFavoriteResponse> list = f.service.favorites(f.alice, LAT, LNG);
        assertEquals(1, list.size());
        assertTrue(list.get(0).detailsAvailable());
        assertEquals("Real Paws Vet", list.get(0).place().name());
        assertEquals("openstreetmap", list.get(0).place().source());
        assertTrue(list.get(0).place().distanceKm() < 1);
        assertTrue(osm.queries.get(osm.queries.size() - 1).contains("node(1001);"));

        NearbyPlaceItem shop = f.service.details(f.alice, "osm-way-2002");
        assertEquals("Corner Pet Shop", shop.name());
        assertEquals(NearbyCategory.PET_STORE, shop.category());

        // Overpass down: the favorite is still listed with its saved name, details are unavailable
        FakeOverpass down = new FakeOverpass(query -> {
            throw new OverpassException("OpenStreetMap (Overpass) did not respond in time");
        }, Instant::now);
        Fixture g = new Fixture(new GooglePlacesService(props(""), Instant::now), down);
        g.service.addFavorite(g.alice, new NearbyFavoriteRequest("osm-node-1001", "My vet", NearbyCategory.VET_CLINIC));
        List<NearbyFavoriteResponse> offline = g.service.favorites(g.alice, LAT, LNG);
        assertEquals("My vet", offline.get(0).name());
        assertFalse(offline.get(0).detailsAvailable());
        ApiException e = assertThrows(ApiException.class, () -> g.service.details(g.alice, "osm-node-1001"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
    }

    // ---------- Helpers ----------

    private static NearbyProperties props(String key) {
        NearbyProperties p = new NearbyProperties();
        p.setPlacesApiKey(key);
        return p;
    }

    private static NearbyProperties overpassProps(String url) {
        NearbyProperties p = new NearbyProperties();
        p.getOverpass().setUrl(url);
        return p;
    }

    /** OpenStreetMap turned off (nearby.overpass.enabled=false): search goes Google -> sample as before. */
    private static OverpassService overpassOff() {
        NearbyProperties p = new NearbyProperties();
        p.getOverpass().setEnabled(false);
        return new OverpassService(p, Instant::now);
    }

    /**
     * The canned Overpass answer: the whole sample for a search, or just the asked element for a details
     * query such as "way(2002);".
     */
    private static String overpassAnswer(String query) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(node|way|relation)\\((\\d+)\\);").matcher(query);
        if (!m.find()) {
            return OVERPASS_RESPONSE;
        }
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root =
                    (com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(OVERPASS_RESPONSE);
            com.fasterxml.jackson.databind.node.ArrayNode keep = JSON.createArrayNode();
            for (JsonNode e : root.path("elements")) {
                if (e.path("type").asText().equals(m.group(1)) && e.path("id").asText().equals(m.group(2))) {
                    keep.add(e);
                    break;
                }
            }
            root.set("elements", keep);
            return JSON.writeValueAsString(root);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** OverpassService with the network call replaced: records each query and answers from a function. */
    private static class FakeOverpass extends OverpassService {
        final List<String> queries = new ArrayList<>();
        private final java.util.function.Function<String, String> answer;

        FakeOverpass(java.util.function.Function<String, String> answer, java.util.function.Supplier<Instant> clock) {
            super(new NearbyProperties(), clock);
            this.answer = answer;
        }

        @Override
        protected String fetch(String query) {
            queries.add(query);
            return answer.apply(query);
        }
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    private static NearbyPlaceItem item(String id, String name, Double lat, Double lng, Double rating) {
        return new NearbyPlaceItem(id, name, NearbyCategory.OTHER, null, lat, lng, rating, null, null, null, null, null,
                null, "google");
    }

    private static List<String> ids(List<NearbyPlaceItem> items) {
        return items.stream().map(NearbyPlaceItem::placeId).toList();
    }

    private static HttpServer fakeServer(int status, String responseBody, AtomicInteger hits,
                                         AtomicReference<String> seenKey, AtomicReference<String> seenMask,
                                         AtomicReference<String> seenUri, AtomicReference<String> seenBody)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1", exchange -> {
            hits.incrementAndGet();
            seenKey.set(exchange.getRequestHeaders().getFirst("X-Goog-Api-Key"));
            seenMask.set(exchange.getRequestHeaders().getFirst("X-Goog-FieldMask"));
            seenUri.set(exchange.getRequestURI().toString());
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        return server;
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "toString" -> "Fake" + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> handler.apply(method.getName(), args);
                });
    }

    /** In-memory repositories with the seeded sample directory and two users. */
    private static class Fixture {
        final List<NearbySamplePlace> samples = new ArrayList<>();
        final List<NearbySavedPlace> saved = new ArrayList<>();
        final User alice = user(1L, "alice@example.com");
        final User bob = user(2L, "bob@example.com");
        final NearbyPlaceService service;

        Fixture(GooglePlacesService google) {
            // Noon in Dhaka by default
            this(google, () -> Instant.parse("2026-01-01T06:00:00Z"));
        }

        Fixture(GooglePlacesService google, java.util.function.Supplier<Instant> clock) {
            // OpenStreetMap off by default, so the older tests see Google -> sample exactly as before
            this(google, overpassOff(), clock);
        }

        Fixture(GooglePlacesService google, OverpassService overpass) {
            this(google, overpass, () -> Instant.parse("2026-01-01T06:00:00Z"));
        }

        Fixture(GooglePlacesService google, OverpassService overpass, java.util.function.Supplier<Instant> clock) {
            long id = 1;
            for (NearbySamplePlace s : NearbySampleSeeder.build()) {
                s.setId(id++);
                samples.add(s);
            }
            NearbySamplePlaceRepository sampleRepo = fake(NearbySamplePlaceRepository.class, (name, args) ->
                    switch (name) {
                        case "findAll" -> List.copyOf(samples);
                        case "findById" -> samples.stream().filter(s -> s.getId().equals(args[0])).findFirst();
                        case "count" -> (long) samples.size();
                        default -> throw new UnsupportedOperationException(name);
                    });
            NearbySavedPlaceRepository savedRepo = fake(NearbySavedPlaceRepository.class, (name, args) ->
                    switch (name) {
                        case "findByUserOrderByCreatedAtDesc" -> saved.stream()
                                .filter(s -> same(s.getUser(), (User) args[0]))
                                .sorted((x, y) -> y.getCreatedAt().compareTo(x.getCreatedAt()))
                                .toList();
                        case "findByUserAndPlaceId" -> saved.stream()
                                .filter(s -> same(s.getUser(), (User) args[0]) && s.getPlaceId().equals(args[1]))
                                .findFirst();
                        case "countByUser" -> saved.stream().filter(s -> same(s.getUser(), (User) args[0])).count();
                        case "save" -> {
                            NearbySavedPlace s = (NearbySavedPlace) args[0];
                            if (s.getId() == null) {
                                s.setId((long) saved.size() + 100);
                                s.setCreatedAt(Instant.now().plusMillis(saved.size()));
                                saved.add(s);
                            }
                            yield s;
                        }
                        case "delete" -> {
                            saved.remove(args[0]);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(name);
                    });
            NearbyProperties p = new NearbyProperties();
            service = new NearbyPlaceService(p, google, overpass, sampleRepo, savedRepo, ZoneId.of("Asia/Dhaka"),
                    clock);
        }

        private static boolean same(User a, User b) {
            return Objects.equals(a.getId(), b.getId());
        }

        private static User user(Long id, String email) {
            User u = new User();
            u.setId(id);
            u.setEmail(email);
            u.setFullName(email);
            return u;
        }
    }
}
