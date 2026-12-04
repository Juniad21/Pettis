package com.pettis.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String frontendUrl,
        String backendUrl,
        String timezone,
        Jwt jwt,
        Cloudinary cloudinary,
        Ntfy ntfy,
        Upload upload,
        Scan scan) {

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
