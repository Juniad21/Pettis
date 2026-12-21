// Settings for YouTube.
// Feature: Education Hub.
package com.pettis.education.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * YouTube Data API v3 settings for related videos (Stage 4, Education Hub).
 * The key comes from YOUTUBE_API_KEY, is optional (the hub works without it) and is never logged.
 */
@Component
@ConfigurationProperties(prefix = "youtube")
public class YoutubeProperties {

    public static final String DEFAULT_BASE_URL = "https://www.googleapis.com/youtube/v3";

    private String apiKey = "";
    private String baseUrl = DEFAULT_BASE_URL;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.trim().replaceAll("/+$", "");
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "YoutubeProperties[configured=" + isConfigured() + "]";
    }
}
