// Typed app.* settings (addresses, JWT, Cloudinary, ntfy, uploads).
// Feature: Shared code.
package com.pettis.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * Typed "app.*" settings. publicBaseUrl is the address people open in a browser (QR codes, email and notification
 * links); mediaBaseUrl is where uploaded photos are served from. Build links with PublicLinks, never by hand.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String frontendUrl,
        String backendUrl,
        String timezone,
        Jwt jwt,
        Cloudinary cloudinary,
        Ntfy ntfy,
        Upload upload,
        Scan scan,
        String publicBaseUrl,
        String mediaBaseUrl) {

    @ConstructorBinding
    public AppProperties {
    }

    /** Without the two base URLs: they fall back to frontendUrl and backendUrl. */
    public AppProperties(String frontendUrl, String backendUrl, String timezone, Jwt jwt, Cloudinary cloudinary,
                         Ntfy ntfy, Upload upload, Scan scan) {
        this(frontendUrl, backendUrl, timezone, jwt, cloudinary, ntfy, upload, scan, null, null);
    }

    public record Jwt(String secret, long expirationMinutes) {}

    public record Cloudinary(String cloudName, String apiKey, String apiSecret, String folder) {
        public boolean isConfigured() {
            return notBlank(cloudName) && notBlank(apiKey) && notBlank(apiSecret);
        }

        private static boolean notBlank(String s) {
            return s != null && !s.isBlank();
        }
    }

    public record Ntfy(boolean enabled, String baseUrl) {}

    public record Upload(String dir) {}

    public record Scan(long debounceSeconds) {}
}
