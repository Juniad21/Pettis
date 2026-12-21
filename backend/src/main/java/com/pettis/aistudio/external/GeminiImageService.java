// Asks Google Gemini to make a picture.
// Feature: AI Pet Images.
package com.pettis.aistudio.external;

import com.pettis.assistant.external.GeminiProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.storage.ImageBytes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Makes pictures with the Gemini image models for the AI Pet Studio (Module 3, Moune):
 * POST {gemini.base-url}/interactions with the same key as the AI assistant (gemini.api-key), sent only in the
 * {@code x-goog-api-key} header. The key is never put in a URL, logged or included in an error. Google's error text
 * and our request body are never passed to the user: every failure becomes a short, friendly ApiException.
 */
@Service
public class GeminiImageService {

    private static final Logger log = LoggerFactory.getLogger(GeminiImageService.class);

    public static final long MAX_RESULT_BYTES = 8L * 1024 * 1024;
    /** Interactions API revision shown in Google's image generation guide. */
    static final String API_REVISION = "2026-05-20";

    public static final String NOT_AVAILABLE = "Image generation is not available right now";
    public static final String NOT_GENERATED =
            "The image could not be generated for that request, try a different description";
    public static final String BUSY = "The image service is busy right now. Please try again in a few minutes.";
    public static final String TEMPORARY = "Image generation is not available right now. Please try again later.";

    /** A picture Gemini returned, already checked (known image format, at most 8 MB). */
    public record GeneratedImage(byte[] bytes, String mimeType) {}

    /** A friendly failure. temporary is true when the request never really ran (network, timeout, 5xx). */
    public static class ImageGenerationException extends ApiException {
        private final boolean temporary;

        public ImageGenerationException(HttpStatus status, String message, boolean temporary) {
            super(status, message);
            this.temporary = temporary;
        }

        public boolean isTemporary() {
            return temporary;
        }
    }

    private final GeminiProperties props;
    private final String imageModel;
    private final RestClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    public GeminiImageService(GeminiProperties props,
                              @Value("${app.gemini.image-model:gemini-nano-banana-2.1}") String imageModel,
                              @Value("${app.gemini.image-timeout-seconds:60}") int timeoutSeconds) {
        this.props = props;
        this.imageModel = imageModel == null || imageModel.isBlank() ? "gemini-nano-banana-2.1" : imageModel.trim();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)));
        this.http = RestClient.builder().requestFactory(factory).build();
        if (props.isConfigured()) {
            log.info("Gemini image studio is on: model={}", this.imageModel);
        } else {
            log.warn("GEMINI_API_KEY is not set. AI pet pictures are turned off and the page says so.");
        }
    }

    public boolean isConfigured() {
        return props.isConfigured();
    }

    public String model() {
        return imageModel;
    }

    /**
     * One square PNG from the prompt and, optionally, a reference photo (already checked by the caller).
     * Never call this inside a database transaction: it can take up to the configured timeout.
     */
    public GeneratedImage generate(String prompt, byte[] photo, String photoMime) {
        if (!isConfigured()) {
            throw new ImageGenerationException(HttpStatus.SERVICE_UNAVAILABLE, NOT_AVAILABLE, false);
        }
        List<Map<String, Object>> input = new ArrayList<>();
        input.add(Map.of("type", "text", "text", prompt));
        if (photo != null && photo.length > 0) {
            input.add(Map.of("type", "image", "mime_type", photoMime,
                    "data", Base64.getEncoder().encodeToString(photo)));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", imageModel);
        body.put("input", input);
        body.put("response_format", Map.of("type", "image", "mime_type", "image/png", "aspect_ratio", "1:1"));

        String raw;
        try {
            // ===== IMPORTANT: external call to Google Gemini, makes the picture =====
            raw = http.post()
                    .uri(props.getBaseUrl() + "/interactions")
                    .header("x-goog-api-key", props.getApiKey())
                    .header("Api-Revision", API_REVISION)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.warn("Gemini image request failed: HTTP {}", status); // Google's body is not logged or returned
            throw forStatus(status);
        } catch (ResourceAccessException e) {
            boolean timeout = hasCause(e, HttpTimeoutException.class)
                    || hasCause(e, java.net.SocketTimeoutException.class);
            log.warn("Gemini image request failed: {}", timeout ? "timeout" : "network error");
            throw new ImageGenerationException(HttpStatus.SERVICE_UNAVAILABLE, TEMPORARY, true);
        } catch (RuntimeException e) {
            log.warn("Gemini image request failed: {}", e.getClass().getSimpleName());
            throw new ImageGenerationException(HttpStatus.SERVICE_UNAVAILABLE, TEMPORARY, true);
        }

        JsonNode tree;
        try {
            tree = raw == null || raw.isBlank() ? null : mapper.readTree(raw);
        } catch (Exception e) {
            log.warn("Gemini image response could not be read: {}", e.getClass().getSimpleName());
            throw new ImageGenerationException(HttpStatus.UNPROCESSABLE_ENTITY, NOT_GENERATED, false);
        }
        GeneratedImage image = extractImage(tree);
        if (image == null) {
            log.info("Gemini image response had no usable image");
            throw new ImageGenerationException(HttpStatus.UNPROCESSABLE_ENTITY, NOT_GENERATED, false);
        }
        return image;
    }

    // ---------- pure helpers ----------

    /** Short, user-safe failure for an HTTP error status from Gemini. */
    static ImageGenerationException forStatus(int status) {
        if (status == 429) {
            return new ImageGenerationException(HttpStatus.TOO_MANY_REQUESTS, BUSY, true);
        }
        if (status == 400) {
            // a blocked or unsupported request: the user can try a different description
            return new ImageGenerationException(HttpStatus.UNPROCESSABLE_ENTITY, NOT_GENERATED, false);
        }
        if (status == 401 || status == 403 || status == 404) {
            // wrong key or model name: a server setup problem, not the user's
            return new ImageGenerationException(HttpStatus.SERVICE_UNAVAILABLE, NOT_AVAILABLE, true);
        }
        return new ImageGenerationException(HttpStatus.SERVICE_UNAVAILABLE, TEMPORARY, true);
    }

    /**
     * Finds the generated picture without relying on one exact response shape: first in the model output steps
     * (steps[type=model_output].content[type=image].data, as Google's guide shows), then anywhere in the tree,
     * skipping "thought" steps. An image is an object with a base64 string in data (or inline_data.data /
     * inlineData.data) together with an image mime type or a type of "image". The bytes must be PNG, JPEG or WEBP
     * and at most 8 MB. Returns null when nothing qualifies.
     */
    public static GeneratedImage extractImage(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode steps = root.path("steps");
        if (steps.isArray()) {
            for (JsonNode step : steps) {
                if ("model_output".equals(step.path("type").asText(""))) {
                    GeneratedImage found = walk(step);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return walk(root);
    }

    private static GeneratedImage walk(JsonNode start) {
        Deque<JsonNode> queue = new ArrayDeque<>();
        queue.add(start);
        int visited = 0;
        while (!queue.isEmpty() && visited++ < 10_000) {
            JsonNode node = queue.pollFirst();
            if (node.isObject()) {
                if ("thought".equals(node.path("type").asText(""))) {
                    continue;
                }
                GeneratedImage image = asImage(node);
                if (image != null) {
                    return image;
                }
                for (Iterator<JsonNode> it = node.elements(); it.hasNext(); ) {
                    JsonNode child = it.next();
                    if (child.isContainerNode()) {
                        queue.addLast(child);
                    }
                }
            } else if (node.isArray()) {
                for (JsonNode child : node) {
                    if (child.isContainerNode()) {
                        queue.addLast(child);
                    }
                }
            }
        }
        return null;
    }

    private static GeneratedImage asImage(JsonNode node) {
        JsonNode holder = node;
        JsonNode data = node.get("data");
        if (data == null || !data.isTextual()) {
            holder = node.has("inline_data") ? node.get("inline_data") : node.get("inlineData");
            data = holder == null ? null : holder.get("data");
        }
        if (data == null || !data.isTextual() || data.asText().isEmpty()) {
            return null;
        }
        String mime = firstText(holder, "mime_type", "mimeType");
        if (mime == null) {
            mime = firstText(node, "mime_type", "mimeType");
        }
        boolean typedImage = "image".equals(node.path("type").asText(""));
        if (!typedImage && (mime == null || !mime.toLowerCase().startsWith("image/"))) {
            return null;
        }
        String b64 = data.asText();
        if ((long) b64.length() * 3 / 4 > MAX_RESULT_BYTES + 3) {
            return null;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(b64);
        } catch (IllegalArgumentException e) {
            try {
                bytes = Base64.getMimeDecoder().decode(b64);
            } catch (IllegalArgumentException e2) {
                return null;
            }
        }
        if (bytes.length == 0 || bytes.length > MAX_RESULT_BYTES) {
            return null;
        }
        String sniffed = ImageBytes.sniff(bytes);
        return sniffed == null ? null : new GeneratedImage(bytes, sniffed);
    }

    private static String firstText(JsonNode node, String... names) {
        if (node == null) {
            return null;
        }
        for (String n : names) {
            JsonNode v = node.get(n);
            if (v != null && v.isTextual() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        return null;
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
