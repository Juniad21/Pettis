package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.lostfound.dto.PetReportDtos.CompareField;
import com.pettis.lostfound.dto.PetReportDtos.CompareFlag;
import com.pettis.lostfound.dto.PetReportDtos.PetReportRequest;
import com.pettis.lostfound.dto.PetReportDtos.PetReportSummary;
import com.pettis.lostfound.dto.PetReportDtos.SearchLevel;
import com.pettis.lostfound.dto.PetReportDtos.WeatherAdvice;
import com.pettis.lostfound.exception.PetReportFieldException;
import com.pettis.lostfound.external.LostFoundWeatherProperties;
import com.pettis.lostfound.external.LostFoundWeatherService;
import com.pettis.lostfound.external.LostFoundWeatherService.Advisory;
import com.pettis.lostfound.external.LostFoundWeatherService.Current;
import com.pettis.lostfound.external.LostFoundWeatherService.Forecast;
import com.pettis.lostfound.external.LostFoundWeatherService.Hour;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportSize;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.repository.PetReportRepository;
import com.pettis.lostfound.service.PetReportService;
import com.pettis.lostfound.service.PetReportService.MatchScore;
import com.pettis.petid.repository.PetRepository;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Module 2 (Lost &amp; Found) unit tests - plain JUnit, no Spring context, no database and no network.
 * Repositories are JDK proxies; Open-Meteo is a fake fetcher returning canned JSON.
 */
class LostFoundUnitTests {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final LocalDate SEEN = LocalDate.of(2026, 3, 1);
    private static final AppProperties PROPS =
            new AppProperties(null, null, "Asia/Dhaka", null, null, null, null, null);

    // ---------- haversine ----------

    @Test
    void haversineZeroForSamePoint() {
        assertEquals(0.0, PetReportService.haversineKm(23.81, 90.41, 23.81, 90.41), 1e-9);
    }

    @Test
    void haversineOneDegreeOfLatitudeIsAbout111Km() {
        assertEquals(111.19, PetReportService.haversineKm(23.0, 90.0, 24.0, 90.0), 0.05);
    }

    @Test
    void haversineDhakaToChattogram() {
        // Dhaka (23.8103, 90.4125) to Chattogram (22.3569, 91.7832): about 213 km in a straight line
        double km = PetReportService.haversineKm(23.8103, 90.4125, 22.3569, 91.7832);
        assertTrue(km > 205 && km < 220, "was " + km);
    }

    // ---------- match score ----------

    private static PetReport report(PetReportType type, String species, String color, String breed,
                                    PetReportSize size, PetReportGender gender, LocalDate date, Double lat, Double lng,
                                    String description) {
        PetReport r = new PetReport();
        r.setType(type);
        r.setStatus(PetReportStatus.OPEN);
        r.setSpecies(species);
        r.setColor(color);
        r.setBreed(breed);
        r.setSizeLabel(size);
        r.setGender(gender);
        r.setEventDate(date);
        r.setLatitude(lat);
        r.setLongitude(lng);
        r.setDescription(description);
        r.setLocationText("Mirpur 10, Dhaka");
        return r;
    }

    private static PetReport missingDog() {
        return report(PetReportType.MISSING, "Dog", "Brown and white", "Labrador", PetReportSize.MEDIUM,
                PetReportGender.MALE, SEEN, 23.8070, 90.3685, "Friendly, red collar with bell, limps on left leg");
    }

    private static PetReport foundDog() {
        return report(PetReportType.FOUND, "dog", "brown, white", "Labrador", PetReportSize.MEDIUM,
                PetReportGender.MALE, SEEN.plusDays(3), 23.8100, 90.3700, "Wearing a red collar with a bell, limps");
    }

    @Test
    void perfectMatchScoresHighWithReasons() {
        MatchScore s = PetReportService.scoreMatch(missingDog(), foundDog());
        assertTrue(s.score() >= 90, "was " + s.score());
        assertTrue(s.reasons().contains("Same color: brown, white"), s.reasons().toString());
        assertTrue(s.reasons().contains("Same breed: Labrador"), s.reasons().toString());
        assertTrue(s.reasons().contains("Found 3 days after last seen"), s.reasons().toString());
        assertTrue(s.reasons().stream().anyMatch(r -> r.endsWith("km apart")), s.reasons().toString());
        assertTrue(s.reasons().stream().anyMatch(r -> r.startsWith("Shared details:")), s.reasons().toString());
    }

    @Test
    void differentSpeciesNeverMatches() {
        PetReport cat = foundDog();
        cat.setSpecies("Cat");
        MatchScore s = PetReportService.scoreMatch(missingDog(), cat);
        assertEquals(0, s.score());
        assertEquals(List.of("Different species"), s.reasons());
    }

    @Test
    void colorCarriesItsWeight() {
        PetReport otherColor = foundDog();
        otherColor.setColor("black");
        int same = PetReportService.scoreMatch(missingDog(), foundDog()).score();
        int diff = PetReportService.scoreMatch(missingDog(), otherColor).score();
        // Color is 25 of 100 points
        assertEquals(PetReportService.W_COLOR, same - diff, 2);
        assertTrue(PetReportService.scoreMatch(missingDog(), otherColor).reasons().contains("Different color"));
    }

    @Test
    void breedSimilarityGivesPartialPoints() {
        PetReport exact = foundDog();
        PetReport similar = foundDog();
        similar.setBreed("Labrador Retriever");
        PetReport other = foundDog();
        other.setBreed("Poodle");
        int e = PetReportService.scoreMatch(missingDog(), exact).score();
        int s = PetReportService.scoreMatch(missingDog(), similar).score();
        int o = PetReportService.scoreMatch(missingDog(), other).score();
        assertTrue(e > s && s > o, e + " > " + s + " > " + o);
    }

    @Test
    void foundBeforeMissingGetsNoDatePoints() {
        PetReport early = foundDog();
        early.setEventDate(SEEN.minusDays(2));
        MatchScore s = PetReportService.scoreMatch(missingDog(), early);
        assertTrue(s.score() <= 100 - PetReportService.W_DATE + 1, "was " + s.score());
        assertTrue(s.reasons().contains("Found 2 days before it went missing"), s.reasons().toString());
    }

    @Test
    void datePointsFadeOutAfterSixtyDays() {
        PetReport week = foundDog();
        week.setEventDate(SEEN.plusDays(7));
        PetReport month = foundDog();
        month.setEventDate(SEEN.plusDays(35));
        PetReport late = foundDog();
        late.setEventDate(SEEN.plusDays(61));
        int w = PetReportService.scoreMatch(missingDog(), week).score();
        int m = PetReportService.scoreMatch(missingDog(), month).score();
        int l = PetReportService.scoreMatch(missingDog(), late).score();
        assertTrue(w > m && m > l, w + " > " + m + " > " + l);
        assertEquals(w - PetReportService.W_DATE, l, 1);
    }

    @Test
    void distanceFullWithin5KmAndNoneBeyond50() {
        PetReport near = foundDog(); // about 0.4 km away
        PetReport far = foundDog();
        far.setLatitude(24.5);       // about 77 km north
        int n = PetReportService.scoreMatch(missingDog(), near).score();
        int f = PetReportService.scoreMatch(missingDog(), far).score();
        assertEquals(PetReportService.W_DISTANCE, n - f, 2);
    }

    @Test
    void missingCoordinatesAreSkippedNotPenalised() {
        PetReport noCoords = foundDog();
        noCoords.setLatitude(null);
        noCoords.setLongitude(null);
        PetReport far = foundDog();
        far.setLatitude(24.5);
        MatchScore skipped = PetReportService.scoreMatch(missingDog(), noCoords);
        assertFalse(skipped.reasons().stream().anyMatch(r -> r.contains("km apart")), skipped.reasons().toString());
        assertTrue(skipped.score() > PetReportService.scoreMatch(missingDog(), far).score());
    }

    @Test
    void unknownGenderIsNeutral() {
        PetReport base = foundDog();
        base.setColor("black"); // keep the score below 100 so the difference is visible
        PetReport same = foundDog();
        same.setColor("black");
        PetReport unknown = foundDog();
        unknown.setColor("black");
        unknown.setGender(PetReportGender.UNKNOWN);
        PetReport other = foundDog();
        other.setColor("black");
        other.setGender(PetReportGender.FEMALE);
        int s = PetReportService.scoreMatch(missingDog(), same).score();
        int u = PetReportService.scoreMatch(missingDog(), unknown).score();
        int o = PetReportService.scoreMatch(missingDog(), other).score();
        assertTrue(s >= u && u > o, s + " >= " + u + " > " + o);
    }

    @Test
    void weakMatchStaysBelowThreshold() {
        PetReport weak = report(PetReportType.FOUND, "Dog", "black", "Poodle", PetReportSize.SMALL,
                PetReportGender.FEMALE, SEEN.plusDays(90), 25.0, 91.5, "Very quiet, no collar");
        int score = PetReportService.scoreMatch(missingDog(), weak).score();
        assertTrue(score < PetReportService.MATCH_THRESHOLD, "was " + score);
        assertTrue(PetReportService.scoreMatch(missingDog(), foundDog()).score() >= PetReportService.MATCH_THRESHOLD);
    }

    // ---------- compare ----------

    @Test
    void compareFlagMatchDifferentUnknown() {
        assertEquals(CompareFlag.MATCH, PetReportService.flagFor(List.of("Labrador", " labrador ")));
        assertEquals(CompareFlag.DIFFERENT, PetReportService.flagFor(List.of("Labrador", "Poodle")));
        assertEquals(CompareFlag.UNKNOWN, PetReportService.flagFor(java.util.Arrays.asList("Labrador", null)));
        assertEquals(CompareFlag.UNKNOWN, PetReportService.flagFor(List.of("Labrador", " ")));
    }

    @Test
    void compareFieldsPerRow() {
        PetReport a = missingDog();
        PetReport b = foundDog();
        b.setColor("brown");
        b.setBreed(null);
        b.setSizeLabel(PetReportSize.LARGE);
        Map<String, CompareField> rows = new java.util.HashMap<>();
        PetReportService.compareFields(List.of(a, b)).forEach(f -> rows.put(f.field(), f));
        assertEquals(CompareFlag.MATCH, rows.get("species").flag());   // "Dog" vs "dog"
        assertEquals(CompareFlag.MATCH, rows.get("color").flag());     // share "brown"
        assertEquals(CompareFlag.UNKNOWN, rows.get("breed").flag());   // one breed missing
        assertEquals(CompareFlag.DIFFERENT, rows.get("sizeLabel").flag());
        assertEquals(CompareFlag.DIFFERENT, rows.get("type").flag());  // MISSING vs FOUND
        assertEquals(CompareFlag.MATCH, rows.get("eventDate").flag()); // 3 days apart
        assertEquals(CompareFlag.MATCH, rows.get("locationText").flag()); // under 5 km
        assertEquals(2, rows.get("color").values().size());
    }

    // ---------- weather advisory ----------

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 15, 10, 0);

    private static List<Hour> clearHours(int count) {
        List<Hour> hours = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            hours.add(new Hour(NOW.plusHours(i), 24.0, 5, 8.0, 1));
        }
        return hours;
    }

    private static Forecast forecast(double feels, double wind, int code, double precip, List<Hour> hours) {
        return new Forecast(new Current(NOW, feels, feels, precip, code, wind), hours);
    }

    @Test
    void advisoryGood() {
        Advisory a = LostFoundWeatherService.assess(forecast(24, 8, 1, 0, clearHours(30)));
        assertEquals(SearchLevel.GOOD, a.level());
        assertNotNull(a.windowStart());
        assertEquals(a.windowStart().plusHours(2), a.windowEnd());
        assertFalse(a.tips().isEmpty());
    }

    @Test
    void advisoryCautionForWindRainOrWarmth() {
        assertEquals(SearchLevel.CAUTION, LostFoundWeatherService.assess(forecast(24, 30, 1, 0, clearHours(30))).level());
        assertEquals(SearchLevel.CAUTION, LostFoundWeatherService.assess(forecast(35, 8, 1, 0, clearHours(30))).level());
        assertEquals(SearchLevel.CAUTION, LostFoundWeatherService.assess(forecast(8, 8, 1, 0, clearHours(30))).level());
        List<Hour> rainy = clearHours(30);
        rainy.set(0, new Hour(NOW, 24.0, 70, 8.0, 3));
        Advisory a = LostFoundWeatherService.assess(forecast(24, 8, 3, 0, rainy));
        assertEquals(SearchLevel.CAUTION, a.level());
        assertTrue(a.reasons().contains("70% chance of rain"), a.reasons().toString());
        assertTrue(a.tips().stream().anyMatch(t -> t.contains("hide from rain")), a.tips().toString());
    }

    @Test
    void advisoryPoorForThunderstorm() {
        Advisory a = LostFoundWeatherService.assess(forecast(24, 8, 95, 2, clearHours(30)));
        assertEquals(SearchLevel.POOR, a.level());
        assertTrue(a.reasons().get(0).startsWith("Thunderstorm"));
    }

    @Test
    void advisoryPoorForHeavyRainAndStrongWind() {
        assertEquals(SearchLevel.POOR, LostFoundWeatherService.assess(forecast(24, 8, 65, 9, clearHours(30))).level());
        assertEquals(SearchLevel.POOR, LostFoundWeatherService.assess(forecast(24, 45, 1, 0, clearHours(30))).level());
    }

    @Test
    void advisoryPoorForExtremeTemperatures() {
        Advisory hot = LostFoundWeatherService.assess(forecast(40, 8, 0, 0, clearHours(30)));
        assertEquals(SearchLevel.POOR, hot.level());
        assertTrue(hot.tips().stream().anyMatch(t -> t.contains("Pavement")), hot.tips().toString());
        Advisory cold = LostFoundWeatherService.assess(forecast(3, 8, 0, 0, clearHours(30)));
        assertEquals(SearchLevel.POOR, cold.level());
        assertTrue(cold.tips().stream().anyMatch(t -> t.contains("Cold night")), cold.tips().toString());
    }

    @Test
    void bestWindowSkipsStormAndPrefersDaylight() {
        List<Hour> hours = clearHours(30);
        for (int i = 0; i < 4; i++) { // storm 10:00-13:00
            hours.set(i, new Hour(NOW.plusHours(i), 24.0, 90, 30.0, 95));
        }
        Advisory a = LostFoundWeatherService.assess(forecast(24, 30, 95, 5, hours));
        assertEquals(SearchLevel.POOR, a.level());
        assertEquals(NOW.plusHours(4), a.windowStart()); // 14:00, first clear daylight pair
        assertEquals(SearchLevel.GOOD, a.windowLevel());
        assertTrue(a.windowStart().getHour() >= 6 && a.windowStart().getHour() < 19);
    }

    @Test
    void weatherCodeLabels() {
        assertEquals("Clear sky", LostFoundWeatherService.weatherLabel(0));
        assertEquals("Overcast", LostFoundWeatherService.weatherLabel(3));
        assertEquals("Rain", LostFoundWeatherService.weatherLabel(63));
        assertEquals("Thunderstorm", LostFoundWeatherService.weatherLabel(95));
        assertEquals("Unknown", LostFoundWeatherService.weatherLabel(null));
    }

    // ---------- Open-Meteo parsing and cache ----------

    private static final String SAMPLE = """
            {"latitude":23.8,"longitude":90.4,"timezone":"Asia/Dhaka",
             "current":{"time":"2026-03-15T10:00","interval":900,"temperature_2m":27.4,
                        "apparent_temperature":29.1,"precipitation":0.0,"weather_code":2,"wind_speed_10m":11.2},
             "hourly":{"time":["2026-03-15T10:00","2026-03-15T11:00","2026-03-15T12:00"],
                       "temperature_2m":[27.4,28.6,null],"precipitation_probability":[10,20,35],
                       "wind_speed_10m":[11.2,12.0,13.1],"weather_code":[2,2,3]}}
            """;

    private static JsonNode json(String s) {
        try {
            return JSON.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void parsesNormalResponse() {
        Forecast f = LostFoundWeatherService.parseForecast(json(SAMPLE));
        assertNotNull(f);
        assertEquals(27.4, f.current().temperatureC());
        assertEquals(29.1, f.current().apparentC());
        assertEquals(2, f.current().weatherCode());
        assertEquals(LocalDateTime.of(2026, 3, 15, 10, 0), f.current().time());
        assertEquals(3, f.hours().size());
        assertNull(f.hours().get(2).temperatureC()); // null in the array is kept as unknown
        assertEquals(35, f.hours().get(2).rainProbability());
    }

    @Test
    void parsesEmptyResponseAsNull() {
        assertNull(LostFoundWeatherService.parseForecast(json("{}")));
        assertNull(LostFoundWeatherService.parseForecast(null));
        assertNull(LostFoundWeatherService.parseForecast(json("{\"current\":{}}")));
    }

    @Test
    void cacheReturnsStoredValueWithin15Minutes() {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-03-15T04:00:00Z"));
        LostFoundWeatherService svc = new LostFoundWeatherService(new LostFoundWeatherProperties(), now::get, uri -> {
            calls.incrementAndGet();
            assertTrue(uri.toString().startsWith("https://api.open-meteo.com/v1/forecast?"), uri.toString());
            assertTrue(uri.toString().contains("forecast_days=2"));
            return json(SAMPLE);
        });
        WeatherAdvice first = svc.forCoordinates(23.8103, 90.4125);
        assertTrue(first.available());
        assertEquals("Weather data by Open-Meteo.com", first.attribution());
        assertEquals("Partly cloudy", first.conditions());
        svc.forCoordinates(23.8149, 90.4101); // same 2-decimal cell
        now.set(now.get().plus(Duration.ofMinutes(14)));
        svc.forCoordinates(23.81, 90.41);
        assertEquals(1, calls.get());
        now.set(now.get().plus(Duration.ofMinutes(2))); // 16 minutes after the first call
        svc.forCoordinates(23.81, 90.41);
        assertEquals(2, calls.get());
        svc.forCoordinates(22.36, 91.78); // a different place
        assertEquals(3, calls.get());
    }

    @Test
    void weatherFailureNeverThrows() {
        LostFoundWeatherService svc = new LostFoundWeatherService(new LostFoundWeatherProperties(), Instant::now,
                uri -> {
                    throw new org.springframework.web.client.ResourceAccessException("timeout");
                });
        WeatherAdvice a = svc.forCoordinates(23.81, 90.41);
        assertFalse(a.available());
        assertNotNull(a.message());
        assertFalse(svc.forReport(null, null, "Mirpur 10, Dhaka").available());
        assertFalse(svc.forReport(null, null, "").available());
        assertFalse(svc.forCoordinates(123, 90).available());
    }

    @Test
    void geocodesFirstPartOfLocationWhenNoCoordinates() {
        List<String> urls = new ArrayList<>();
        Function<URI, JsonNode> fetcher = uri -> {
            urls.add(uri.toString());
            if (uri.getHost().startsWith("geocoding")) {
                return json("{\"results\":[{\"name\":\"Mirpur\",\"latitude\":23.80,\"longitude\":90.36,"
                        + "\"country\":\"Bangladesh\"}]}");
            }
            return json(SAMPLE);
        };
        LostFoundWeatherService svc = new LostFoundWeatherService(new LostFoundWeatherProperties(), Instant::now, fetcher);
        WeatherAdvice a = svc.forReport(null, null, "Mirpur 10, Dhaka");
        assertTrue(a.available());
        assertEquals("Mirpur, Bangladesh", a.placeName());
        assertTrue(urls.get(0).contains("name=Mirpur%2010") && urls.get(0).contains("count=10"), urls.get(0));
        // No geocoding result: available=false, no exception
        LostFoundWeatherService none = new LostFoundWeatherService(new LostFoundWeatherProperties(), Instant::now,
                uri -> json("{}"));
        assertFalse(none.forReport(null, null, "Nowhere").available());
    }

    @Test
    void geocodingPrefersTheResultInTheNamedCity() {
        // Real Open-Meteo answer for "Mirpur": Mirpur Khas (Pakistan) comes first, Mirpur in Dhaka later
        JsonNode results = json("{\"results\":["
                + "{\"name\":\"Mirpur Khas\",\"latitude\":25.53,\"longitude\":69.01,\"admin1\":\"Sindh\",\"country\":\"Pakistan\"},"
                + "{\"name\":\"Mirpur\",\"latitude\":23.80,\"longitude\":90.36,\"admin1\":\"Dhaka Division\","
                + "\"country\":\"Bangladesh\"}]}");
        LostFoundWeatherService.Place dhaka = LostFoundWeatherService.parsePlace(results, "Mirpur 10, Dhaka");
        assertEquals(23.80, dhaka.lat());
        assertEquals("Mirpur, Dhaka Division, Bangladesh", dhaka.name());
        // Without a hint the first result is used
        assertEquals(25.53, LostFoundWeatherService.parsePlace(results, "Mirpur").lat());
        assertNull(LostFoundWeatherService.parsePlace(json("{\"results\":[]}"), "Mirpur"));
        assertNull(LostFoundWeatherService.parsePlace(json("{}"), "Mirpur"));
    }

    @Test
    void blankWeatherUrlsFallBackToDefaults() {
        LostFoundWeatherProperties p = new LostFoundWeatherProperties();
        p.setBaseUrl("");
        p.setGeocodingUrl("   ");
        assertEquals(LostFoundWeatherProperties.DEFAULT_BASE_URL, p.getBaseUrl());
        assertEquals(LostFoundWeatherProperties.DEFAULT_GEOCODING_URL, p.getGeocodingUrl());
        p.setBaseUrl("http://localhost:9999/v1/");
        assertEquals("http://localhost:9999/v1", p.getBaseUrl());
    }

    // ---------- service rules with fake repositories ----------

    private static User user(long id, String name) {
        User u = new User();
        u.setId(id);
        u.setFullName(name);
        return u;
    }

    private static PetReportRequest request(LocalDate date, Double lat, Double lng) {
        return new PetReportRequest(PetReportType.MISSING, null, "Bruno", "Dog", "Labrador", "Brown", PetReportSize.MEDIUM,
                PetReportGender.MALE, 3, "Friendly dog with a red collar", null, null, date, "Mirpur 10, Dhaka",
                lat, lng, "Junaid", "+880 1712 345345", null);
    }

    /** A fake repository: someone else's report is never found; counts and saves are recorded. */
    private static PetReportRepository fakeRepo(long openCount, List<Object> saved) {
        return (PetReportRepository) Proxy.newProxyInstance(PetReportRepository.class.getClassLoader(),
                new Class<?>[] {PetReportRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "findByIdAndReporter" -> Optional.empty();
                    case "countByReporterAndStatus" -> openCount;
                    case "save" -> {
                        saved.add(args[0]);
                        yield args[0];
                    }
                    case "delete" -> {
                        saved.add("deleted");
                        yield null;
                    }
                    case "toString" -> "FakePetReportRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static PetRepository noPets() {
        return (PetRepository) Proxy.newProxyInstance(PetRepository.class.getClassLoader(),
                new Class<?>[] {PetRepository.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "findByIdAndOwner" -> Optional.empty();
                    case "toString" -> "FakePetRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void anotherUsersReportCannotBeUpdatedDeletedOrResolved() {
        List<Object> saved = new ArrayList<>();
        PetReportService svc = new PetReportService(fakeRepo(0, saved), noPets(), PROPS);
        User stranger = user(2, "Stranger");
        ApiException up = assertThrows(ApiException.class, () -> svc.update(stranger, 1L, request(SEEN, null, null)));
        ApiException del = assertThrows(ApiException.class, () -> svc.delete(stranger, 1L));
        ApiException res = assertThrows(ApiException.class, () -> svc.setResolved(stranger, 1L, true));
        assertEquals(HttpStatus.NOT_FOUND, up.getStatus());
        assertEquals(HttpStatus.NOT_FOUND, del.getStatus());
        assertEquals(HttpStatus.NOT_FOUND, res.getStatus());
        assertTrue(saved.isEmpty());
    }

    @Test
    void twentyOpenReportsIsTheLimit() {
        List<Object> saved = new ArrayList<>();
        User me = user(1, "Junaid");
        PetReportService full = new PetReportService(fakeRepo(20, saved), noPets(), PROPS);
        ApiException ex = assertThrows(ApiException.class, () -> full.create(me, request(SEEN, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(ex.getMessage().contains("20 open reports"));
        assertTrue(saved.isEmpty());

        PetReportService ok = new PetReportService(fakeRepo(19, saved), noPets(), PROPS);
        var created = ok.create(me, request(SEEN, null, null));
        assertEquals(1, saved.size());
        assertTrue(created.mine());
        assertEquals(PetReportStatus.OPEN, created.status());
        assertEquals("+880 1712 345345", created.contactPhone());
    }

    @Test
    void pickingSomeoneElsesPetIsRejected() {
        PetReportService svc = new PetReportService(fakeRepo(0, new ArrayList<>()), noPets(), PROPS);
        PetReportRequest base = request(SEEN, null, null);
        PetReportRequest withPet = new PetReportRequest(base.type(), 99L, base.petName(), base.species(), base.breed(),
                base.color(), base.sizeLabel(), base.gender(), base.approxAgeYears(), base.description(),
                base.distinguishingMarks(), base.photoUrl(), base.eventDate(), base.locationText(), null, null,
                base.contactName(), base.contactPhone(), base.contactEmail());
        PetReportFieldException ex = assertThrows(PetReportFieldException.class, () -> svc.create(user(1, "A"), withPet));
        assertTrue(ex.getFieldErrors().containsKey("petId"));
    }

    @Test
    void dateCannotBeInTheFuture() {
        LocalDate today = LocalDate.of(2026, 3, 15);
        PetReportService.validate(request(today, null, null), today); // today is fine
        PetReportFieldException ex = assertThrows(PetReportFieldException.class,
                () -> PetReportService.validate(request(today.plusDays(1), null, null), today));
        assertEquals("The date cannot be in the future", ex.getFieldErrors().get("eventDate"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void latitudeAndLongitudeComeAsAPair() {
        LocalDate today = LocalDate.of(2026, 3, 15);
        PetReportService.validate(request(today, 23.8, 90.4), today);
        PetReportService.validate(request(today, null, null), today);
        PetReportFieldException onlyLat = assertThrows(PetReportFieldException.class,
                () -> PetReportService.validate(request(today, 23.8, null), today));
        assertTrue(onlyLat.getFieldErrors().containsKey("longitude"));
        PetReportFieldException onlyLng = assertThrows(PetReportFieldException.class,
                () -> PetReportService.validate(request(today, null, 90.4), today));
        assertTrue(onlyLng.getFieldErrors().containsKey("latitude"));
        assertThrows(PetReportFieldException.class, () -> PetReportService.validate(request(today, 95.0, 90.4), today));
        assertThrows(PetReportFieldException.class, () -> PetReportService.validate(request(today, 23.8, 190.0), today));
    }

    // ---------- privacy ----------

    @Test
    void phoneMasking() {
        assertEquals("+880 17** ***345", PetReportService.maskPhone("+880 1712 345345"));
        assertEquals("017*****345", PetReportService.maskPhone("01712345345"));
        assertEquals("****45", PetReportService.maskPhone("123445"));
        assertNull(PetReportService.maskPhone(null));
        assertNull(PetReportService.maskPhone("  "));
    }

    @Test
    void listSummaryHidesFullPhoneAndEmail() {
        PetReport r = foundDog();
        r.setId(7L);
        r.setReporter(user(1, "Junaid"));
        r.setContactPhone("+880 1712 345345");
        r.setContactEmail("someone@example.com");
        PetReportSummary s = PetReportService.toSummary(r, user(2, "Other"), null);
        assertEquals("+880 17** ***345", s.maskedPhone());
        assertTrue(s.contactAvailable());
        assertFalse(s.mine());
        assertFalse(s.toString().contains("someone@example.com"));
        assertFalse(s.toString().contains("1712 345345"));
    }
}
