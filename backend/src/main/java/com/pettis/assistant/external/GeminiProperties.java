// Settings for Google Gemini.
// Feature: AI Pet Assistant.
package com.pettis.assistant.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Gemini settings for the AI Pet Assistant (Stage 5). The key comes from GEMINI_API_KEY and is never logged. */
@Component
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    private String apiKey = "";
    private String model = "gemini-2.5-flash-lite";
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model == null || model.isBlank() ? "gemini-2.5-flash-lite" : model.trim();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl == null || baseUrl.isBlank()
                ? "https://generativelanguage.googleapis.com/v1beta"
                : baseUrl.trim().replaceAll("/+$", "");
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "GeminiProperties[model=" + model + ", configured=" + isConfigured() + "]";
    }
}
