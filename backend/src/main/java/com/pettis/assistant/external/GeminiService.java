// Asks Google Gemini for a text answer.
// Feature: AI Pet Assistant.
package com.pettis.assistant.external;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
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
 * Calls the Google Gemini REST API (Stage 5):
 * POST {baseUrl}/models/{model}:generateContent with the key in the {@code x-goog-api-key} header.
 * The key is never put in the URL, never logged and never included in an exception message.
 * Every failure (HTTP error, timeout, empty or blocked answer) becomes a {@link GeminiException}
 * whose message is short and safe to show to the user.
 */
@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);
    static final int MAX_OUTPUT_TOKENS = 600;
    static final double TEMPERATURE = 0.6;

    /** One earlier chat turn. role is "user" or "model" (Gemini's names). */
    public record Turn(String role, String text) {}

    /** Failure talking to Gemini. The message is human-readable and never contains the API key. */
    public static class GeminiException extends RuntimeException {
        public GeminiException(String message) {
            super(message);
        }
    }

    private final GeminiProperties props;
    private final RestClient http;

    public GeminiService(GeminiProperties props) {
        this.props = props;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().requestFactory(factory).build();
        if (props.isConfigured()) {
            log.info("Gemini assistant is on: model={}", props.getModel());
        } else {
            log.warn("GEMINI_API_KEY is not set. The AI assistant answers with offline tips instead.");
        }
    }

    public boolean isConfigured() {
        return props.isConfigured();
    }

    public String model() {
        return props.getModel();
    }

    /**
     * Asks Gemini one question with the system prompt and earlier turns (oldest first).
     * Returns the answer text, never blank. Throws {@link GeminiException} on any failure.
     */
    public String generate(String systemPrompt, List<Turn> history, String question) {
        if (!isConfigured()) {
            throw new GeminiException("Gemini API key is not set");
        }
        List<Map<String, Object>> contents = new ArrayList<>();
        for (Turn t : history) {
            contents.add(content(t.role(), t.text()));
        }
        contents.add(content("user", question));
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", contents,
                "generationConfig", Map.of("maxOutputTokens", MAX_OUTPUT_TOKENS, "temperature", TEMPERATURE));

        JsonNode response;
        try {
            // ===== IMPORTANT: external call to Google Gemini, writes the answer =====
            response = http.post()
                    .uri(props.getBaseUrl() + "/models/{model}:generateContent", props.getModel())
                    .header("x-goog-api-key", props.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("Gemini request failed: HTTP {}", status); // body not logged: it is not needed
            throw new GeminiException(messageForStatus(status));
        } catch (ResourceAccessException e) {
            boolean timeout = hasCause(e, HttpTimeoutException.class)
                    || hasCause(e, java.net.SocketTimeoutException.class);
            log.warn("Gemini request failed: {}", timeout ? "timeout" : "network error");
            throw new GeminiException(timeout ? "Gemini took too long to answer" : "Gemini is unreachable");
        } catch (RuntimeException e) {
            log.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            throw new GeminiException("Gemini request failed");
        }

        String text = extractText(response);
        if (text.isBlank()) {
            String blocked = blockReason(response);
            throw new GeminiException(blocked != null
                    ? "Gemini blocked this answer (" + blocked + ")"
                    : "Gemini returned an empty answer");
        }
        return text;
    }

    // ---------- Pure helpers (unit tested) ----------

    /** Joins candidates[0].content.parts[*].text. Returns "" for null, empty, malformed or blocked responses. */
    public static String extractText(JsonNode response) {
        if (response == null) {
            return "";
        }
        JsonNode parts = response.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            JsonNode text = part.get("text");
            if (text != null && text.isTextual() && !part.path("thought").asBoolean(false)) {
                sb.append(text.asText());
            }
        }
        return sb.toString().trim();
    }

    /** The block reason (promptFeedback.blockReason or a SAFETY-type finishReason), or null if not blocked. */
    public static String blockReason(JsonNode response) {
        if (response == null) {
            return null;
        }
        String prompt = response.path("promptFeedback").path("blockReason").asText("");
        if (!prompt.isBlank()) {
            return prompt;
        }
        String finish = response.path("candidates").path(0).path("finishReason").asText("");
        return switch (finish) {
            case "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII" -> finish;
            default -> null;
        };
    }

    /** Short, user-safe text for an HTTP error status from Gemini. */
    public static String messageForStatus(int status) {
        return switch (status) {
            case 429 -> "Gemini quota exceeded";
            case 400, 401, 403 -> "Gemini rejected the API key";
            case 404 -> "Gemini model not found (check GEMINI_MODEL)";
            default -> status >= 500 ? "Gemini is temporarily unavailable" : "Gemini request failed (HTTP " + status + ")";
        };
    }

    private static Map<String, Object> content(String role, String text) {
        return Map.of("role", role, "parts", List.of(Map.of("text", text == null ? "" : text)));
    }

    private static boolean hasCause(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
