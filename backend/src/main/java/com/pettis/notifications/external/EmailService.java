// Sends email through Brevo, Resend or SendGrid.
// Feature: Notifications.
package com.pettis.notifications.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends transactional email through an external HTTP API: Brevo (default), Resend or SendGrid,
 * selected with reminder.provider. Request formats follow each provider's official docs:
 * <ul>
 *   <li>Brevo: POST https://api.brevo.com/v3/smtp/email, header {@code api-key}, 201 on success</li>
 *   <li>Resend: POST https://api.resend.com/emails, header {@code Authorization: Bearer}, 200 on success</li>
 *   <li>SendGrid: POST https://api.sendgrid.com/v3/mail/send, header {@code Authorization: Bearer}, 202 on success</li>
 * </ul>
 * {@link #send} never throws. It returns a {@link SendResult} whose message is short, human-friendly and
 * never contains the API key. The key is never logged.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final List<String> PROVIDERS = List.of("brevo", "resend", "sendgrid");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_DETAIL = 160;

    /** Outcome of one send. {@code message} is safe to show in the dashboard. */
    public record SendResult(boolean success, String message) {
        static SendResult ok(String message) {
            return new SendResult(true, message);
        }

        static SendResult failed(String message) {
            return new SendResult(false, message);
        }
    }

    private final String provider;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;
    private final RestClient http;
    /** Test-only replacement for the provider's scheme+host, e.g. http://127.0.0.1:54321. Null in production. */
    private String baseUrlOverride;

    public EmailService(@Value("${reminder.provider:brevo}") String provider,
                        @Value("${reminder.api-key:}") String apiKey,
                        @Value("${reminder.sender-email:}") String senderEmail,
                        @Value("${reminder.sender-name:Pettis}") String senderName) {
        this.provider = provider == null || provider.isBlank() ? "brevo" : provider.trim().toLowerCase(Locale.ROOT);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.senderEmail = senderEmail == null ? "" : senderEmail.trim();
        this.senderName = senderName == null || senderName.isBlank() ? "Pettis" : senderName.trim();
        // JDK HttpClient (not HttpURLConnection): it can read the error body of a 401 reply to a POST,
        // which is where Brevo explains an IP block.
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.http = RestClient.builder().requestFactory(factory).build();
        log.info("Email service: provider={}, configured={}, senderEmailSet={}",
                this.provider, isConfigured(), !this.senderEmail.isEmpty());
    }

    /**
     * For unit tests only: send to a local fake server instead of the real provider host.
     * The provider's path (/v3/smtp/email, /emails, /v3/mail/send) is kept.
     */
    public void setBaseUrlOverrideForTests(String baseUrl) {
        this.baseUrlOverride = baseUrl == null || baseUrl.isBlank() ? null : baseUrl.replaceAll("/+$", "");
    }

    public boolean isConfigured() {
        return configurationProblem() == null;
    }

    /** Why sending is disabled, or null when the provider, API key and sender email are all set. */
    public String configurationProblem() {
        if (!PROVIDERS.contains(provider)) {
            return "EMAIL_PROVIDER \"" + provider + "\" is not supported. Use brevo, resend or sendgrid.";
        }
        if (apiKey.isEmpty() || senderEmail.isEmpty()) {
            return "Email API key or sender email is not set. Add EMAIL_API_KEY and EMAIL_SENDER_EMAIL "
                    + "to backend/.env and restart the backend.";
        }
        return null;
    }

    public String provider() {
        return provider;
    }

    public String senderEmail() {
        return senderEmail;
    }

    /** Sends one HTML email. Never throws; on failure the result explains why. */
    public SendResult send(String toEmail, String toName, String subject, String html) {
        String problem = configurationProblem();
        if (problem != null) {
            log.info("Email not sent (not configured, provider={}): \"{}\" to {}", provider, subject, toEmail);
            return SendResult.failed(problem);
        }
        if (toEmail == null || toEmail.isBlank()) {
            log.warn("Email not sent: no recipient address");
            return SendResult.failed("No recipient email address.");
        }
        String name = toName == null || toName.isBlank() ? toEmail : toName;
        try {
            // ===== IMPORTANT: external call to the email provider =====
            switch (provider) {
                case "resend" -> http.post()
                        .uri(url("https://api.resend.com", "/emails"))
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "from", senderName + " <" + senderEmail + ">",
                                "to", List.of(toEmail),
                                "subject", subject,
                                "html", html))
                        .retrieve()
                        .toBodilessEntity();
                case "sendgrid" -> http.post()
                        .uri(url("https://api.sendgrid.com", "/v3/mail/send"))
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "personalizations", List.of(Map.of("to", List.of(Map.of("email", toEmail, "name", name)))),
                                "from", Map.of("email", senderEmail, "name", senderName),
                                "subject", subject,
                                "content", List.of(Map.of("type", "text/html", "value", html))))
                        .retrieve()
                        .toBodilessEntity();
                default -> http.post()
                        .uri(url("https://api.brevo.com", "/v3/smtp/email"))
                        .header("api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "sender", Map.of("name", senderName, "email", senderEmail),
                                "to", List.of(Map.of("email", toEmail, "name", name)),
                                "subject", subject,
                                "htmlContent", html))
                        .retrieve()
                        .toBodilessEntity();
            }
            return SendResult.ok("Email sent to " + toEmail + ".");
        } catch (RestClientResponseException e) {
            String reason = hideKey(describeHttpError(e.getStatusCode().value(), e.getResponseBodyAsString()));
            log.warn("{} email to {} failed (HTTP {}): {}", provider, toEmail, e.getStatusCode().value(), reason);
            return SendResult.failed(reason);
        } catch (ResourceAccessException e) {
            // Connect/read timeout, DNS failure or connection refused
            log.warn("{} email to {} failed: could not reach the API ({})", provider, toEmail,
                    e.getCause() == null ? "I/O error" : e.getCause().getClass().getSimpleName());
            return SendResult.failed("Could not reach " + label() + ". Check the internet connection and try again.");
        } catch (Exception e) {
            log.warn("{} email to {} failed: {}", provider, toEmail, e.getClass().getSimpleName());
            return SendResult.failed("Sending through " + label() + " failed unexpectedly. See the backend log.");
        }
    }

    private String url(String productionBase, String path) {
        return (baseUrlOverride == null ? productionBase : baseUrlOverride) + path;
    }

    /** Display name of the provider, e.g. "Brevo". */
    String label() {
        return switch (provider) {
            case "resend" -> "Resend";
            case "sendgrid" -> "SendGrid";
            default -> "Brevo";
        };
    }

    /** Turns a provider error response into a short reason. Order matters: specific causes before 401/403. */
    String describeHttpError(int status, String body) {
        String detail = providerMessage(body);
        String text = ((body == null ? "" : body) + " " + detail).toLowerCase(Locale.ROOT);

        if (text.contains("unrecognised ip") || text.contains("unrecognized ip")
                || (provider.equals("brevo") && text.contains("ip address") && (status == 401 || status == 403))) {
            return "Brevo blocked this IP; add it under Security > Authorised IPs or disable IP blocking.";
        }
        boolean senderProblem = text.contains("sender") || text.contains("from address")
                || text.contains("domain is not verified") || text.contains("not verified")
                || text.contains("testing emails");
        if (senderProblem && (status == 400 || status == 403 || status == 422)) {
            return "Sender email is not verified in " + label() + ". Verify " + senderEmail
                    + " (or its domain) in your " + label() + " account, or change EMAIL_SENDER_EMAIL.";
        }
        if (status == 401 || status == 403) {
            return "API key rejected by " + label() + " (HTTP " + status + "). Check EMAIL_API_KEY in backend/.env.";
        }
        if (status == 402 || text.contains("credit")) {
            return label() + " account has no email credits left (HTTP " + status + ").";
        }
        if (status == 429) {
            return label() + " rate limit or daily quota reached (HTTP 429). Try again later.";
        }
        if (status >= 500) {
            return label() + " had a server error (HTTP " + status + "). Try again later.";
        }
        return label() + " rejected the email (HTTP " + status + ")" + (detail.isEmpty() ? "." : ": " + detail);
    }

    /** Pulls the readable message out of a provider error body (Brevo/Resend "message", SendGrid errors[0].message). */
    static String providerMessage(String body) {
        if (body == null || body.isBlank()) return "";
        String msg;
        try {
            JsonNode root = JSON.readTree(body);
            JsonNode node = root.path("errors").path(0).path("message");
            if (node.isMissingNode() || node.isNull()) node = root.path("message");
            msg = node.isTextual() ? node.asText() : "";
        } catch (Exception notJson) {
            msg = body;
        }
        msg = msg.replaceAll("\\s+", " ").trim();
        return msg.length() > MAX_DETAIL ? msg.substring(0, MAX_DETAIL) + "..." : msg;
    }

    /** Belt and braces: the key must never reach the dashboard, even if a provider echoes it back. */
    private String hideKey(String message) {
        return apiKey.isEmpty() ? message : message.replace(apiKey, "[hidden]");
    }
}
