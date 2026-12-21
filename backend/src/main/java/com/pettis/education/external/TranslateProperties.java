// Settings for Google Translate.
// Feature: Education Hub.
package com.pettis.education.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Google Cloud Translation API (v2) settings for translating guides (Stage 4, Education Hub).
 * The key comes from TRANSLATE_API_KEY, is optional (the hub works without it) and is never logged.
 */
@Component
@ConfigurationProperties(prefix = "translate")
public class TranslateProperties {

    public static final String DEFAULT_BASE_URL = "https://translation.googleapis.com/language/translate/v2";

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
        return "TranslateProperties[configured=" + isConfigured() + "]";
    }
}
