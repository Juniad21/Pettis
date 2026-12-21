// Asks Open-Meteo if now is a good time to search.
// Feature: Lost and Found.
package com.pettis.lostfound.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.pettis.lostfound.dto.PetReportDtos.SearchLevel;
import com.pettis.lostfound.dto.PetReportDtos.WeatherAdvice;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * "Is now a good time to go out and search?" for Lost &amp; Found (Module 2), from the free Open-Meteo API
 * (no key). GET {baseUrl}/forecast?latitude&amp;longitude&amp;current=..&amp;hourly=..&amp;forecast_days=2&amp;timezone=auto.
 * Results are cached for 15 minutes per coordinates rounded to 2 decimals. This class never throws:
 * any failure, timeout or missing location returns available=false with a short message.
 */
@Service
public class LostFoundWeatherService {

    private static final Logger log = LoggerFactory.getLogger(LostFoundWeatherService.class);
    public static final Duration CACHE_TTL = Duration.ofMinutes(15);
    public static final String ATTRIBUTION = "Weather data by Open-Meteo.com";
    static final int MAX_CACHE_ENTRIES = 500;
    /** Place names repeat across countries ("Mirpur" is in Dhaka and in Pakistan), so a few are compared. */
    static final int GEOCODE_CANDIDATES = 10;
    static final String USER_AGENT = "Pettis/0.1 (student pet-care app; Lost & Found search conditions)";

    // Advisory thresholds (apparent temperature in degrees C, wind in km/h, rain probability in %)
    public static final double POOR_WIND = 40;
    public static final double CAUTION_WIND = 25;
    public static final double POOR_COLD = 5;
    public static final double POOR_HOT = 38;
    public static final double CAUTION_COLD = 10;
    public static final double CAUTION_HOT = 33;
    public static final int CAUTION_RAIN_PROBABILITY = 50;
    /** mm per hour; 7.6 mm/h is the usual "heavy rain" line. */
    public static final double HEAVY_RAIN_MM = 7.6;

    /** Current conditions. apparentC may be null (the hourly series has no apparent temperature). */
    public record Current(LocalDateTime time, Double temperatureC, Double apparentC, Double precipitationMm,
                          Integer weatherCode, Double windKmh) {}

    public record Hour(LocalDateTime time, Double temperatureC, Integer rainProbability, Double windKmh,
                       Integer weatherCode) {}

    public record Forecast(Current current, List<Hour> hours) {}

    public record Advisory(SearchLevel level, List<String> reasons, List<String> tips, LocalDateTime windowStart,
                           LocalDateTime windowEnd, SearchLevel windowLevel, Integer rainProbabilityNow) {}

    private record CacheEntry(WeatherAdvice advice, Instant expiresAt) {}

    public record Place(double lat, double lng, String name) {}

    private final LostFoundWeatherProperties props;
    private final Supplier<Instant> clock;
    private final Function<URI, JsonNode> fetcher;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<String, Place> places = new ConcurrentHashMap<>();

    @Autowired
    public LostFoundWeatherService(LostFoundWeatherProperties props) {
        this(props, Instant::now, defaultFetcher());
    }

    /** For tests: a fake clock and a fake HTTP call, so nothing reaches the network. */
    public LostFoundWeatherService(LostFoundWeatherProperties props, Supplier<Instant> clock,
                                   Function<URI, JsonNode> fetcher) {
        this.props = props;
        this.clock = clock;
        this.fetcher = fetcher;
    }

    private static Function<URI, JsonNode> defaultFetcher() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(6));
        RestClient http = RestClient.builder().requestFactory(factory)
                .defaultHeader("User-Agent", USER_AGENT).build();
        // ===== IMPORTANT: external call to Open-Meteo, reads the weather =====
        return uri -> http.get().uri(uri).accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
    }

    /** Weather for exact coordinates (the form's "Check search conditions" button). Never throws. */
    public WeatherAdvice forCoordinates(double lat, double lng) {
        return forCoordinates(lat, lng, null);
    }

    /** Uses the coordinates when present, otherwise geocodes the first part of the location text. Never throws. */
    public WeatherAdvice forReport(Double lat, Double lng, String locationText) {
        if (lat != null && lng != null) {
            return forCoordinates(lat, lng, null);
        }
        try {
            Place place = geocode(locationText);
            if (place == null) {
                return unavailable("We could not find this location on the map, so no weather is shown.");
            }
            return forCoordinates(place.lat(), place.lng(), place.name());
        } catch (RuntimeException e) {
            log.warn("Open-Meteo geocoding failed: {}", e.getClass().getSimpleName());
            return unavailable("Weather is unavailable right now (location lookup failed).");
        }
    }

    private WeatherAdvice forCoordinates(double lat, double lng, String placeName) {
        if (!Double.isFinite(lat) || !Double.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
            return unavailable("The location is out of range.");
        }
        String key = cacheKey(lat, lng);
        Instant now = clock.get();
        CacheEntry hit = cache.get(key);
        if (hit != null && now.isBefore(hit.expiresAt())) {
            return withPlace(hit.advice(), placeName);
        }
        try {
            URI uri = UriComponentsBuilder.fromHttpUrl(props.getBaseUrl() + "/forecast")
                    .queryParam("latitude", round2(lat))
                    .queryParam("longitude", round2(lng))
                    .queryParam("current", "temperature_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m")
                    .queryParam("hourly", "temperature_2m,precipitation_probability,wind_speed_10m,weather_code")
                    .queryParam("forecast_days", 2)
                    .queryParam("timezone", "auto")
                    .encode()
                    .build().toUri();
            Forecast forecast = parseForecast(fetcher.apply(uri));
            if (forecast == null) {
                return unavailable("Weather is unavailable right now (empty forecast).");
            }
            WeatherAdvice advice = toAdvice(forecast, round2(lat), round2(lng));
            remember(key, advice, now);
            return withPlace(advice, placeName);
        } catch (RuntimeException e) {
            // Covers timeouts (ResourceAccessException), HTTP errors and bad JSON
            log.warn("Open-Meteo forecast failed: {}", e.getClass().getSimpleName());
            return unavailable("Weather is unavailable right now. You can still search: stay safe and carry water.");
        }
    }

    private Place geocode(String locationText) {
        String name = firstPart(locationText);
        if (name == null) {
            return null;
        }
        String key = locationText.trim().toLowerCase(Locale.ROOT);
        Place known = places.get(key);
        if (known != null) {
            return known;
        }
        URI uri = UriComponentsBuilder.fromHttpUrl(props.getGeocodingUrl() + "/search")
                .queryParam("name", name)
                .queryParam("count", GEOCODE_CANDIDATES)
                .encode()
                .build().toUri();
        Place place = parsePlace(fetcher.apply(uri), locationText);
        if (place != null) {
            if (places.size() >= MAX_CACHE_ENTRIES) {
                places.clear();
            }
            places.put(key, place);
        }
        return place;
    }

    private void remember(String key, WeatherAdvice advice, Instant now) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(e -> !now.isBefore(e.expiresAt()));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CacheEntry(advice, now.plus(CACHE_TTL)));
    }

    // ---------- Pure helpers (unit tested) ----------

    /** "23.81,90.41": coordinates rounded to 2 decimals (about 1 km), so nearby reports share a cache entry. */
    public static String cacheKey(double lat, double lng) {
        return String.format(Locale.ROOT, "%.2f,%.2f", lat, lng);
    }

    /** "Mirpur 10, Dhaka" becomes "Mirpur 10". Null when there is nothing to look up. */
    public static String firstPart(String locationText) {
        if (locationText == null) {
            return null;
        }
        String first = locationText.split("[,;\\n]")[0].trim();
        if (first.length() > 80) {
            first = first.substring(0, 80);
        }
        return first.length() < 2 ? null : first;
    }

    /** Reads an Open-Meteo forecast. Null when there are no current conditions. Never throws. */
    public static Forecast parseForecast(JsonNode json) {
        if (json == null || !json.path("current").isObject()) {
            return null;
        }
        JsonNode c = json.path("current");
        LocalDateTime time = parseTime(c.path("time").asText(null));
        Current current = new Current(time, num(c, "temperature_2m"), num(c, "apparent_temperature"),
                num(c, "precipitation"), integer(c, "weather_code"), num(c, "wind_speed_10m"));
        if (current.temperatureC() == null && current.weatherCode() == null) {
            return null;
        }
        List<Hour> hours = new ArrayList<>();
        JsonNode h = json.path("hourly");
        JsonNode times = h.path("time");
        if (times.isArray()) {
            for (int i = 0; i < times.size(); i++) {
                LocalDateTime t = parseTime(times.get(i).asText(null));
                if (t == null) {
                    continue;
                }
                hours.add(new Hour(t, numAt(h, "temperature_2m", i), intAt(h, "precipitation_probability", i),
                        numAt(h, "wind_speed_10m", i), intAt(h, "weather_code", i)));
            }
        }
        return new Forecast(current, hours);
    }

    /**
     * Picks a place from an Open-Meteo geocoding response. Prefers the first result whose region or country
     * appears in the rest of the location text ("Mirpur, Dhaka" picks Mirpur in Dhaka, not Mirpur Khas in
     * Pakistan); otherwise the first result. Null when there is no usable result.
     */
    public static Place parsePlace(JsonNode json, String locationText) {
        if (json == null || !json.path("results").isArray()) {
            return null;
        }
        String[] parts = locationText == null ? new String[0] : locationText.split("[,;\n]");
        List<String> hints = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            String h = parts[i].trim().toLowerCase(Locale.ROOT);
            if (h.length() >= 3) {
                hints.add(h);
            }
        }
        JsonNode chosen = null;
        for (JsonNode r : json.path("results")) {
            if (!r.path("latitude").isNumber() || !r.path("longitude").isNumber()) {
                continue;
            }
            if (chosen == null) {
                chosen = r;
            }
            String where = String.join(" ", r.path("admin1").asText(""), r.path("admin2").asText(""),
                    r.path("admin3").asText(""), r.path("country").asText(""), r.path("country_code").asText(""))
                    .toLowerCase(Locale.ROOT);
            if (hints.stream().anyMatch(where::contains)) {
                chosen = r;
                break;
            }
        }
        if (chosen == null) {
            return null;
        }
        String name = chosen.path("name").asText("");
        String region = chosen.path("admin1").asText("");
        String country = chosen.path("country").asText("");
        StringBuilder label = new StringBuilder(name);
        for (String extra : new String[] {region, country}) {
            if (!extra.isBlank() && !extra.equalsIgnoreCase(name)) {
                label.append(label.isEmpty() ? "" : ", ").append(extra);
            }
        }
        return new Place(chosen.path("latitude").asDouble(), chosen.path("longitude").asDouble(),
                label.isEmpty() ? null : label.toString());
    }

    /**
     * The search-conditions advisory from current conditions plus the next 24 hours.
     * POOR: thunderstorm (codes 95-99), heavy rain, wind over 40 km/h, feels-like below 5 or above 38 C.
     * CAUTION: rain chance over 50%, wind over 25 km/h, feels-like below 10 or above 33 C. Otherwise GOOD.
     * The best window is the 2 consecutive hours in the next 24 with the fewest problems, preferring daylight.
     */
    public static Advisory assess(Forecast f) {
        Current c = f.current();
        LocalDateTime now = c.time() != null ? c.time()
                : f.hours().isEmpty() ? null : f.hours().get(0).time();
        Integer rainNow = rainProbabilityAt(f.hours(), now);
        Double feels = c.apparentC() != null ? c.apparentC() : c.temperatureC();

        List<String> reasons = new ArrayList<>();
        SearchLevel level = rate(c.weatherCode(), c.precipitationMm(), c.windKmh(), feels, rainNow, reasons);
        if (level == SearchLevel.GOOD) {
            reasons.add("Conditions are fine for searching right now");
        }

        // Best 2-hour window in the next 24 hours
        LocalDateTime start = null;
        SearchLevel windowLevel = null;
        double best = Double.MAX_VALUE;
        List<Hour> upcoming = new ArrayList<>();
        if (now != null) {
            LocalDateTime from = now.truncatedTo(ChronoUnit.HOURS);
            for (Hour h : f.hours()) {
                if (!h.time().isBefore(from) && h.time().isBefore(from.plusHours(24))) {
                    upcoming.add(h);
                }
            }
        }
        for (int i = 0; i + 1 < upcoming.size(); i++) {
            Hour a = upcoming.get(i);
            Hour b = upcoming.get(i + 1);
            if (!b.time().equals(a.time().plusHours(1))) {
                continue;
            }
            SearchLevel la = rate(a.weatherCode(), null, a.windKmh(), a.temperatureC(), a.rainProbability(), null);
            SearchLevel lb = rate(b.weatherCode(), null, b.windKmh(), b.temperatureC(), b.rainProbability(), null);
            double cost = penalty(la) + penalty(lb) + dark(a) + dark(b)
                    + (zero(a.rainProbability()) + zero(b.rainProbability())) / 200.0
                    + (zero(a.windKmh()) + zero(b.windKmh())) / 200.0;
            if (cost < best) {
                best = cost;
                start = a.time();
                windowLevel = la.ordinal() >= lb.ordinal() ? la : lb;
            }
        }

        List<String> tips = tips(c, feels, rainNow, upcoming);
        return new Advisory(level, List.copyOf(reasons), tips, start, start == null ? null : start.plusHours(2),
                windowLevel, rainNow);
    }

    /** Rates one moment. reasons may be null when only the level is needed. */
    static SearchLevel rate(Integer code, Double precipitationMm, Double windKmh, Double feelsC, Integer rainProbability,
                            List<String> reasons) {
        List<String> poor = new ArrayList<>();
        List<String> caution = new ArrayList<>();
        if (code != null && code >= 95 && code <= 99) {
            poor.add("Thunderstorm: stay indoors until it passes");
        }
        if ((code != null && (code == 65 || code == 67 || code == 82))
                || (precipitationMm != null && precipitationMm >= HEAVY_RAIN_MM)) {
            poor.add("Heavy rain");
        }
        if (windKmh != null && windKmh > POOR_WIND) {
            poor.add(String.format(Locale.ROOT, "Very strong wind (%.0f km/h)", windKmh));
        } else if (windKmh != null && windKmh > CAUTION_WIND) {
            caution.add(String.format(Locale.ROOT, "Windy (%.0f km/h)", windKmh));
        }
        if (feelsC != null && feelsC < POOR_COLD) {
            poor.add(String.format(Locale.ROOT, "Very cold (feels like %.0f°C)", feelsC));
        } else if (feelsC != null && feelsC > POOR_HOT) {
            poor.add(String.format(Locale.ROOT, "Extreme heat (feels like %.0f°C)", feelsC));
        } else if (feelsC != null && feelsC < CAUTION_COLD) {
            caution.add(String.format(Locale.ROOT, "Cold (feels like %.0f°C)", feelsC));
        } else if (feelsC != null && feelsC > CAUTION_HOT) {
            caution.add(String.format(Locale.ROOT, "Hot (feels like %.0f°C)", feelsC));
        }
        if (rainProbability != null && rainProbability > CAUTION_RAIN_PROBABILITY) {
            caution.add(rainProbability + "% chance of rain");
        }
        if (reasons != null) {
            reasons.addAll(poor);
            reasons.addAll(caution);
        }
        return !poor.isEmpty() ? SearchLevel.POOR : !caution.isEmpty() ? SearchLevel.CAUTION : SearchLevel.GOOD;
    }

    /** Readable label for a WMO weather code as used by Open-Meteo. */
    public static String weatherLabel(Integer code) {
        if (code == null) {
            return "Unknown";
        }
        return switch (code) {
            case 0 -> "Clear sky";
            case 1 -> "Mainly clear";
            case 2 -> "Partly cloudy";
            case 3 -> "Overcast";
            case 45, 48 -> "Fog";
            case 51, 53, 55 -> "Drizzle";
            case 56, 57 -> "Freezing drizzle";
            case 61 -> "Light rain";
            case 63 -> "Rain";
            case 65 -> "Heavy rain";
            case 66, 67 -> "Freezing rain";
            case 71, 73, 75 -> "Snow";
            case 77 -> "Snow grains";
            case 80, 81 -> "Rain showers";
            case 82 -> "Violent rain showers";
            case 85, 86 -> "Snow showers";
            case 95 -> "Thunderstorm";
            case 96, 99 -> "Thunderstorm with hail";
            default -> "Unknown";
        };
    }

    static WeatherAdvice toAdvice(Forecast f, double lat, double lng) {
        Advisory a = assess(f);
        Current c = f.current();
        return new WeatherAdvice(true, null, a.level(), a.reasons(), a.tips(), c.temperatureC(), c.apparentC(),
                c.windKmh(), c.precipitationMm(), a.rainProbabilityNow(), c.weatherCode(), weatherLabel(c.weatherCode()),
                a.windowStart() == null ? null : a.windowStart().toString(),
                a.windowEnd() == null ? null : a.windowEnd().toString(), a.windowLevel(), null, lat, lng, ATTRIBUTION);
    }

    public static WeatherAdvice unavailable(String message) {
        return new WeatherAdvice(false, message, null, List.of(), List.of(), null, null, null, null, null, null,
                null, null, null, null, null, null, null, ATTRIBUTION);
    }

    // ---------- private helpers ----------

    private static List<String> tips(Current c, Double feels, Integer rainNow, List<Hour> upcoming) {
        List<String> tips = new ArrayList<>();
        Integer code = c.weatherCode();
        boolean rainy = (code != null && code >= 51 && code <= 99 && !(code >= 71 && code <= 77) && code != 85
                && code != 86) || (rainNow != null && rainNow > CAUTION_RAIN_PROBABILITY);
        if (feels != null && feels > 30) {
            tips.add("Pavement gets very hot: touch it with the back of your hand for 7 seconds. Search early or late"
                    + " and check shady spots, under cars and near water.");
        }
        if (rainy) {
            tips.add("Lost pets hide from rain: check porches, sheds, garages, under parked cars and in drains.");
        }
        Double minNext = upcoming.stream().map(Hour::temperatureC).filter(t -> t != null)
                .min(Double::compare).orElse(null);
        if ((minNext != null && minNext < 12) || (feels != null && feels < 12)) {
            tips.add("Cold night ahead: pets look for warm shelter. Check garages and car engine bays, and leave a"
                    + " worn T-shirt and water at your door.");
        }
        if (c.windKmh() != null && c.windKmh() > CAUTION_WIND) {
            tips.add("Wind carries sound and scent away: walk slowly, stop often and listen.");
        }
        tips.add("Bring a recent photo, treats, a leash and a torch. Quiet dawn and dusk hours are often best.");
        return List.copyOf(tips);
    }

    private static Integer rainProbabilityAt(List<Hour> hours, LocalDateTime now) {
        if (now == null) {
            return null;
        }
        LocalDateTime hour = now.truncatedTo(ChronoUnit.HOURS);
        for (Hour h : hours) {
            if (h.time().equals(hour)) {
                return h.rainProbability();
            }
        }
        return null;
    }

    private static double penalty(SearchLevel l) {
        return l == SearchLevel.POOR ? 10 : l == SearchLevel.CAUTION ? 3 : 0;
    }

    /** Searching in the dark is harder: hours before 06:00 or from 19:00 cost extra. */
    private static double dark(Hour h) {
        int hour = h.time().getHour();
        return hour < 6 || hour >= 19 ? 2 : 0;
    }

    private static double zero(Number n) {
        return n == null ? 0 : n.doubleValue();
    }

    private static WeatherAdvice withPlace(WeatherAdvice a, String placeName) {
        if (placeName == null) {
            return a;
        }
        return new WeatherAdvice(a.available(), a.message(), a.level(), a.reasons(), a.tips(), a.temperatureC(),
                a.apparentTemperatureC(), a.windKmh(), a.precipitationMm(), a.rainProbability(), a.weatherCode(),
                a.conditions(), a.bestWindowStart(), a.bestWindowEnd(), a.bestWindowLevel(), placeName, a.latitude(),
                a.longitude(), a.attribution());
    }

    private static LocalDateTime parseTime(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Double num(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isNumber() ? v.asDouble() : null;
    }

    private static Integer integer(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isNumber() ? v.asInt() : null;
    }

    private static Double numAt(JsonNode h, String field, int i) {
        JsonNode v = h.path(field).path(i);
        return v.isNumber() ? v.asDouble() : null;
    }

    private static Integer intAt(JsonNode h, String field, int i) {
        JsonNode v = h.path(field).path(i);
        return v.isNumber() ? v.asInt() : null;
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
