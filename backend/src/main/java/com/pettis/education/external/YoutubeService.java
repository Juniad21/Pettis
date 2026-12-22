// Finds related videos on YouTube.
// Feature: Education Hub.
package com.pettis.education.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.pettis.education.dto.EducationDtos.VideoItem;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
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
 * Finds related videos with the YouTube Data API v3 (Stage 4):
 * GET {baseUrl}/search?part=snippet&type=video&maxResults=6&safeSearch=strict&relevanceLanguage=..&q=..
 * The key goes in the {@code X-Goog-Api-Key} header, never in the URL, and is never logged.
 * Successful results are cached in memory for one hour per (query, lang) to protect the free quota.
 * This class never throws: any failure (no key, quota, bad key, network) returns an empty list and a flag.
 */
@Service
public class YoutubeService {

    private static final Logger log = LoggerFactory.getLogger(YoutubeService.class);
    static final Duration CACHE_TTL = Duration.ofHours(1);
    static final int MAX_RESULTS = 6;
    static final int MAX_CACHE_ENTRIES = 500;
    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{6,20}");

    /** available=false means the search did not run or failed; message then says why (never the key). */
    public record SearchResult(List<VideoItem> videos, boolean configured, boolean available, String message) {}

    private record CacheEntry(List<VideoItem> videos, Instant expiresAt) {}

    private final YoutubeProperties props;
    private final RestClient http;
    private final Supplier<Instant> clock;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Autowired
    public YoutubeService(YoutubeProperties props) {
        this(props, Instant::now);
    }

    /** For tests: lets the cache clock be moved forward. */
    public YoutubeService(YoutubeProperties props, Supplier<Instant> clock) {
        this.props = props;
        this.clock = clock;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().requestFactory(factory).build();
        if (props.isConfigured()) {
            log.info("YouTube related videos are on");
        } else {
            log.warn("YOUTUBE_API_KEY is not set. Guides are shown without related videos.");
        }
    }

    public boolean isConfigured() {
        return props.isConfigured();
    }

    public SearchResult search(String query, String lang) {
        if (!isConfigured()) {
            return new SearchResult(List.of(), false, false, "YouTube API key is not set");
        }
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return new SearchResult(List.of(), true, false, "Nothing to search for");
        }
        String key = cacheKey(q, lang);
        Instant now = clock.get();
        CacheEntry hit = cache.get(key);
        if (hit != null && now.isBefore(hit.expiresAt())) {
            return new SearchResult(hit.videos(), true, true, null);
        }

        try {
            // ===== IMPORTANT: external call to YouTube, finds videos =====
            JsonNode response = http.get()
                    .uri(props.getBaseUrl() + "/search?part=snippet&type=video&maxResults={max}"
                                    + "&safeSearch=strict&relevanceLanguage={lang}&q={q}",
                            Map.of("max", MAX_RESULTS, "lang", lang, "q", q))
                    .header("X-Goog-Api-Key", props.getApiKey())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            List<VideoItem> videos = parseVideos(response);
            remember(key, videos, now);
            return new SearchResult(videos, true, true, null);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("YouTube search failed: HTTP {}", status); // body not logged
            return new SearchResult(List.of(), true, false, messageForStatus(status));
        } catch (ResourceAccessException e) {
            log.warn("YouTube search failed: network error or timeout");
            return new SearchResult(List.of(), true, false, "YouTube is unreachable right now");
        } catch (RuntimeException e) {
            log.warn("YouTube search failed: {}", e.getClass().getSimpleName());
            return new SearchResult(List.of(), true, false, "YouTube search failed");
        }
    }

    private void remember(String key, List<VideoItem> videos, Instant now) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(e -> !now.isBefore(e.expiresAt()));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CacheEntry(List.copyOf(videos), now.plus(CACHE_TTL)));
    }

    // ---------- Pure helpers (unit tested) ----------

    static String cacheKey(String query, String lang) {
        return lang + "|" + query.trim().toLowerCase(Locale.ROOT);
    }

    /** Reads items[*] of a search response. Skips items without a valid video id. Never throws. */
    public static List<VideoItem> parseVideos(JsonNode response) {
        List<VideoItem> out = new ArrayList<>();
        if (response == null) {
            return out;
        }
        JsonNode items = response.path("items");
        if (!items.isArray()) {
            return out;
        }
        for (JsonNode item : items) {
            String id = item.path("id").path("videoId").asText("");
            if (!VIDEO_ID.matcher(id).matches()) {
                continue;
            }
            JsonNode snippet = item.path("snippet");
            JsonNode thumbs = snippet.path("thumbnails");
            String thumb = firstHttps(thumbs.path("medium").path("url").asText(""),
                    thumbs.path("high").path("url").asText(""),
                    thumbs.path("default").path("url").asText(""));
            if (thumb == null) {
                thumb = "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
            }
            out.add(new VideoItem(id, clip(unescape(snippet.path("title").asText("")), 200),
                    clip(unescape(snippet.path("channelTitle").asText("")), 100), thumb,
                    "https://www.youtube.com/watch?v=" + id));
            if (out.size() >= MAX_RESULTS) {
                break;
            }
        }
        return out;
    }

    /** Short, user-safe text for an HTTP error status from YouTube. */
    public static String messageForStatus(int status) {
        return switch (status) {
            case 403 -> "YouTube quota exceeded or the key is not allowed";
            case 400, 401 -> "YouTube rejected the API key";
            case 429 -> "YouTube quota exceeded";
            default -> status >= 500 ? "YouTube is temporarily unavailable" : "YouTube search failed (HTTP " + status + ")";
        };
    }

    private static String firstHttps(String... urls) {
        for (String u : urls) {
            if (u.startsWith("https://")) {
                return u;
            }
        }
        return null;
    }

    /** YouTube returns titles HTML-escaped; React escapes again, so decode the common entities. */
    static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&amp;", "&");
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
