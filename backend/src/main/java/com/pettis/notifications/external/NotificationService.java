// Sends phone pushes through ntfy.
// Feature: Notifications.
package com.pettis.notifications.external;

import com.pettis.common.config.AppProperties;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Sends instant push notifications through ntfy.sh (https://docs.ntfy.sh/publish/).
 * Free, no account, no API key. The owner just subscribes to their private topic in the ntfy
 * app or at https://ntfy.sh/<topic>. A failure never breaks the request that triggered it.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final AppProperties props;
    private final RestClient http;

    public NotificationService(AppProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * @param title    ASCII only (sent as an HTTP header)
     * @param message  UTF-8 body
     * @param clickUrl optional URL opened when the notification is tapped
     * @param tags     comma separated ntfy emoji tags, e.g. "dog,bell"
     * @return true if ntfy accepted the message
     */
    public boolean send(String topic, String title, String message, String clickUrl, String tags) {
        if (props.ntfy() == null || !props.ntfy().enabled() || props.ntfy().baseUrl() == null
                || props.ntfy().baseUrl().isBlank()) {
            log.info("Phone push is off (NTFY_ENABLED, NTFY_BASE_URL), so \"{}\" was not pushed", title);
            return false;
        }
        if (topic == null || topic.isBlank()) {
            return false;
        }
        try {
            // ===== IMPORTANT: external call to ntfy, a failure is logged and never breaks the caller =====
            RestClient.RequestBodySpec req = http.post()
                    .uri(URI.create(props.ntfy().baseUrl().trim().replaceAll("/+$", "") + "/" + topic))
                    .header("Title", title.replaceAll("[^\\x20-\\x7E]", "").trim())
                    .header("Priority", "high")
                    .header("Tags", tags);
            if (clickUrl != null && !clickUrl.isBlank()) {
                req.header("Click", clickUrl);
            }
            req.body(message).retrieve().toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("ntfy notification failed for topic {}: {}", topic, e.getMessage());
            return false;
        }
    }
}
