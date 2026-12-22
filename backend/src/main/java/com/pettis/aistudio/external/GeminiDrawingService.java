// Lets a free Gemini text model draw the picture when the image models cannot be used.
// Feature: AI Pet Images.
package com.pettis.aistudio.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.attributes.ViewBox;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.pettis.assistant.external.GeminiProperties;
import com.pettis.assistant.external.GeminiService;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Google gives free keys no pictures from its image models (HTTP 429, "limit: 0"). Its text models are free, can look
 * at a photo and can draw: they write the picture as SVG (shapes described in text) and we turn that into a PNG.
 * Same key as the AI assistant. A busy model is skipped and the next one is tried.
 */
@Service
public class GeminiDrawingService {

    private static final Logger log = LoggerFactory.getLogger(GeminiDrawingService.class);

    private static final int SIZE = 1024;
    private static final int MAX_SVG_LENGTH = 300_000;
    private static final Duration ONE_TRY = Duration.ofSeconds(40);
    private static final long NO_NEW_TRY_AFTER_MILLIS = 45_000; // so the person never waits much longer than a minute

    private static final Pattern SVG = Pattern.compile("<svg[\\s>].*</svg>", Pattern.DOTALL);
    /** A drawing never needs these; they could load other files or run code. */
    private static final Pattern NOT_ALLOWED =
            Pattern.compile("<!|<script|<foreignObject|<image|<style|href|url\\(\\s*['\"]?(?!['\"]?#)", Pattern.CASE_INSENSITIVE);

    private static final String HOW_TO_DRAW = """
            You are a professional children's book illustrator who draws with SVG.
            Draw one finished, charming illustration of this picture:
            %s

            Rules:
            - <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024"> with a full background scene.
            - One animal, large, centred and complete, with the correct anatomy of its species.
            - Nothing floats: the ears overlap the head, the head overlaps the neck and body, and legs and tail overlap the body.
              Draw from back to front: background, tail, body, legs, head, ears, face, clothes.
            - If a photo is attached, copy the colours, markings, ears and fur of the pet in the photo.
            - Big expressive eyes with highlights, soft shading with gradients, layered smooth paths, fur and shadows.
            - Use only: svg, defs, g, path, circle, ellipse, rect, polygon, polyline, line, linearGradient,
              radialGradient, stop. No text, style, script, link, image or filter.
            Answer with the SVG only.""";

    /** The finished PNG and the model that drew it. */
    public record Drawing(byte[] png, String model) {}

    private final GeminiProperties props;
    private final List<String> models;
    private final RestClient http;

    public GeminiDrawingService(GeminiProperties props,
                                @Value("${app.gemini.drawing-models:gemini-flash-lite-latest}") List<String> models) {
        this.props = props;
        this.models = models;
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(ONE_TRY);
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /** Draws the picture, or returns empty when no model could do it. Takes 20 to 40 seconds: never in a transaction. */
    public Optional<Drawing> draw(String picture, byte[] photo, String photoMime) {
        long start = System.currentTimeMillis();
        for (String model : models) {
            if (System.currentTimeMillis() - start > NO_NEW_TRY_AFTER_MILLIS) {
                break;
            }
            try {
                byte[] png = toPng(cleanSvg(ask(model, picture, photo, photoMime)));
                return Optional.of(new Drawing(png, model));
            } catch (RestClientResponseException e) {
                log.warn("Drawing with {} failed: HTTP {}", model, e.getStatusCode().value());
            } catch (Exception e) {
                log.warn("Drawing with {} failed: {}", model, e.getClass().getSimpleName());
            }
        }
        return Optional.empty();
    }

    private String ask(String model, String picture, byte[] photo, String photoMime) {
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", HOW_TO_DRAW.formatted(picture)));
        if (photo != null && photo.length > 0) {
            parts.add(Map.of("inline_data",
                    Map.of("mime_type", photoMime, "data", Base64.getEncoder().encodeToString(photo))));
        }
        // ===== IMPORTANT: external call to Google Gemini, draws the picture =====
        JsonNode answer = http.post()
                .uri(props.getBaseUrl() + "/models/{model}:generateContent", model)
                .header("x-goog-api-key", props.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("contents", List.of(Map.of("role", "user", "parts", parts)),
                        "generationConfig", Map.of("maxOutputTokens", 30_000)))
                .retrieve()
                .body(JsonNode.class);
        return GeminiService.extractText(answer);
    }

    /** The SVG inside the answer. Refuses anything that is more than plain shapes. */
    static String cleanSvg(String answer) {
        Matcher m = SVG.matcher(answer == null ? "" : answer);
        if (!m.find() || m.group().length() > MAX_SVG_LENGTH) {
            throw new IllegalArgumentException("The answer has no usable SVG");
        }
        String svg = m.group().replaceAll("(?s)<!--.*?-->", "");
        if (NOT_ALLOWED.matcher(svg).find()) {
            throw new IllegalArgumentException("The SVG has parts that are not allowed");
        }
        return svg.contains("xmlns=") ? svg : svg.replaceFirst("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"");
    }

    static byte[] toPng(String svg) throws Exception {
        SVGDocument drawing = new SVGLoader().load(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
        if (drawing == null) {
            throw new IllegalArgumentException("The SVG could not be read");
        }
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, SIZE, SIZE);
        drawing.render((Component) null, g, new ViewBox(0, 0, SIZE, SIZE));
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", out);
        return out.toByteArray();
    }
}
