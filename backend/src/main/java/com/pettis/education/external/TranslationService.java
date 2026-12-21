// Translates guides with Google Translate.
// Feature: Education Hub.
package com.pettis.education.external;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Translates guide text with the Google Cloud Translation API v2 (Stage 4):
 * POST {baseUrl} with {q: [...], target, source, format: "text"} and the key in the {@code X-Goog-Api-Key}
 * header. The key is never put in the URL, never logged and never included in an exception message.
 * Every failure becomes a {@link TranslationException} with a short message.
 */
@Service
public class TranslationService {

    private static final Logger log = LoggerFactory.getLogger(TranslationService.class);

    /** Longest text sent for one field, so one guide never costs more than this many characters. */
    public static final int MAX_INPUT_CHARS = 6000;

    /** Failure talking to the Translation API. The message is short and never contains the API key. */
    public static class TranslationException extends RuntimeException {
        public TranslationException(String message) {
            super(message);
        }
    }

    private final TranslateProperties props;
    private final RestClient http;

    public TranslationService(TranslateProperties props) {
        this.props = props;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().requestFactory(factory).build();
        if (props.isConfigured()) {
            log.info("Google Translation is on");
        } else {
            log.warn("TRANSLATE_API_KEY is not set. Guides without a saved translation are shown in English.");
        }
    }

    public boolean isConfigured() {
        return props.isConfigured();
    }

    /**
     * Translates each text from source to target and returns the results in the same order.
     * Throws {@link TranslationException} on any failure.
     */
    public List<String> translate(List<String> texts, String source, String target) {
        if (!isConfigured()) {
            throw new TranslationException("Translation API key is not set");
        }
        List<String> q = new ArrayList<>();
        for (String t : texts) {
            q.add(clip(t == null ? "" : t, MAX_INPUT_CHARS));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("q", q);
        body.put("target", target);
        if (source != null && !source.isBlank()) {
            body.put("source", source);
        }
        body.put("format", "text");

        JsonNode response;
        try {
            // ===== IMPORTANT: external call to Google Translate =====
            response = http.post()
                    .uri(props.getBaseUrl())
                    .header("X-Goog-Api-Key", props.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("Translation request failed: HTTP {}", status); // body not logged
            throw new TranslationException(messageForStatus(status));
        } catch (ResourceAccessException e) {
            log.warn("Translation request failed: network error or timeout");
            throw new TranslationException("Translation service is unreachable");
        } catch (RuntimeException e) {
            log.warn("Translation request failed: {}", e.getClass().getSimpleName());
            throw new TranslationException("Translation request failed");
        }
        return parseTranslations(response, q.size());
    }

    // ---------- Pure helpers (unit tested) ----------

    /**
     * Reads data.translations[*].translatedText. Throws {@link TranslationException} if the response is
     * missing, malformed, or has a different number of translations than expected.
     */
    public static List<String> parseTranslations(JsonNode response, int expected) {
        JsonNode list = response == null ? null : response.path("data").path("translations");
        if (list == null || !list.isArray() || list.size() != expected) {
            throw new TranslationException("Translation service returned an unexpected answer");
        }
        List<String> out = new ArrayList<>();
        for (JsonNode t : list) {
            JsonNode text = t.get("translatedText");
            if (text == null || !text.isTextual()) {
                throw new TranslationException("Translation service returned an unexpected answer");
            }
            out.add(text.asText());
        }
        return out;
    }

    /** Short, user-safe text for an HTTP error status from the Translation API. */
    public static String messageForStatus(int status) {
        return switch (status) {
            case 429 -> "Translation quota exceeded";
            case 400, 401, 403 -> "Translation API rejected the key or request";
            default -> status >= 500 ? "Translation service is temporarily unavailable"
                    : "Translation request failed (HTTP " + status + ")";
        };
    }

    /** Cuts text to at most max characters. null stays null. */
    public static String clip(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
