// Settings for the nearby search providers.
// Feature: Nearby Services.
package com.pettis.nearby.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Nearby Services Map settings (Module 2, Anik). The Google Places (New) key comes from GOOGLE_PLACES_API_KEY,
 * is a server secret (never sent to the browser), is optional (sample data is used without it) and is never logged.
 */
@Component
@ConfigurationProperties(prefix = "nearby")
public class NearbyProperties {

    public static final String DEFAULT_BASE_URL = "https://places.googleapis.com/v1";

    private String placesApiKey = "";
    private String placesBaseUrl = DEFAULT_BASE_URL;
    private int defaultRadiusKm = 5;
    private int maxRadiusKm = 30;
    private int cacheMinutes = 30;
    private final Overpass overpass = new Overpass();

    /**
     * Free OpenStreetMap fallback (Overpass API, no key): used when Google Places is not configured or fails.
     * Bound from nearby.overpass.* (url, enabled, timeout-seconds).
     */
    public static class Overpass {
        public static final String DEFAULT_URL = "https://overpass-api.de/api/interpreter";

        private String url = DEFAULT_URL;
        private boolean enabled = true;
        private int timeoutSeconds = 8;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url == null || url.isBlank() ? DEFAULT_URL : url.trim();
        }

        public boolean isEnabled() {
            return enabled;
        }

        /** A blank value keeps the default (on). */
        public void setEnabled(Boolean enabled) {
            this.enabled = enabled == null || enabled;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        /** Kept short (2..25 s) so a slow Overpass server never holds a search for long. */
        public void setTimeoutSeconds(Integer timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds == null ? 8 : Math.max(2, Math.min(timeoutSeconds, 25));
        }
    }

    public Overpass getOverpass() {
        return overpass;
    }

    public boolean isPlacesConfigured() {
        return placesApiKey != null && !placesApiKey.isBlank();
    }

    public String getPlacesApiKey() {
        return placesApiKey;
    }

    public void setPlacesApiKey(String placesApiKey) {
        this.placesApiKey = placesApiKey == null ? "" : placesApiKey.trim();
    }

    public String getPlacesBaseUrl() {
        return placesBaseUrl;
    }

    public void setPlacesBaseUrl(String placesBaseUrl) {
        this.placesBaseUrl = placesBaseUrl == null || placesBaseUrl.isBlank()
                ? DEFAULT_BASE_URL : placesBaseUrl.trim().replaceAll("/+$", "");
    }

    public int getDefaultRadiusKm() {
        return defaultRadiusKm;
    }

    public void setDefaultRadiusKm(int defaultRadiusKm) {
        this.defaultRadiusKm = defaultRadiusKm;
    }

    public int getMaxRadiusKm() {
        return maxRadiusKm;
    }

    /** Google's circle radius tops out at 50 km. */
    public void setMaxRadiusKm(int maxRadiusKm) {
        this.maxRadiusKm = Math.max(1, Math.min(maxRadiusKm, 50));
    }

    public int getCacheMinutes() {
        return cacheMinutes;
    }

    public void setCacheMinutes(int cacheMinutes) {
        this.cacheMinutes = Math.max(0, cacheMinutes);
    }

    /** Default radius kept inside 1..maxRadiusKm. */
    public int effectiveDefaultRadiusKm() {
        return Math.max(1, Math.min(defaultRadiusKm, maxRadiusKm));
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "NearbyProperties[placesConfigured=" + isPlacesConfigured() + "]";
    }
}
