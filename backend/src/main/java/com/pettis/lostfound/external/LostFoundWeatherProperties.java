// Addresses of the Open-Meteo weather service.
// Feature: Lost and Found.
package com.pettis.lostfound.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Open-Meteo URLs for the Lost &amp; Found "search conditions" card (Module 2). Open-Meteo needs no API key.
 * Blank values (e.g. an empty WEATHER_BASE_URL= line in .env) fall back to the public defaults.
 */
@Component
@ConfigurationProperties(prefix = "weather")
public class LostFoundWeatherProperties {

    public static final String DEFAULT_BASE_URL = "https://api.open-meteo.com/v1";
    public static final String DEFAULT_GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1";

    private String baseUrl = DEFAULT_BASE_URL;
    private String geocodingUrl = DEFAULT_GEOCODING_URL;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = clean(baseUrl, DEFAULT_BASE_URL);
    }

    public String getGeocodingUrl() {
        return geocodingUrl;
    }

    public void setGeocodingUrl(String geocodingUrl) {
        this.geocodingUrl = clean(geocodingUrl, DEFAULT_GEOCODING_URL);
    }

    private static String clean(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim().replaceAll("/+$", "");
    }
}
