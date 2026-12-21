// Shapes for places and searches.
// Feature: Nearby Services.
package com.pettis.nearby.dto;

import com.pettis.nearby.model.NearbyCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Nearby Services Map (Module 2, Anik). Nothing here ever carries the Google Places key. */
public final class NearbyDtos {
    private NearbyDtos() {}

    /** Place ids are Google ids (letters, digits, - and _), "osm-{node|way|relation}-{id}" or "sample-{id}". */
    public static final String PLACE_ID_REGEX = "[A-Za-z0-9_-]{1,200}";

    /**
     * One place. openNow, rating, ratingCount, phone, websiteUrl, mapsUrl, distanceKm and openingHours may be null.
     * source is "google", "openstreetmap" or "sample". openingHours is the raw text from OpenStreetMap
     * (for example "Mo-Fr 09:00-18:00"); other sources leave it null.
     */
    public record NearbyPlaceItem(
            String placeId, String name, NearbyCategory category, String address, Double latitude, Double longitude,
            Double rating, Integer ratingCount, Boolean openNow, String phone, String websiteUrl, String mapsUrl,
            Double distanceKm, String source, String openingHours) {

        /** Without opening hours text (Google and sample places). */
        public NearbyPlaceItem(
                String placeId, String name, NearbyCategory category, String address, Double latitude,
                Double longitude, Double rating, Integer ratingCount, Boolean openNow, String phone,
                String websiteUrl, String mapsUrl, Double distanceKm, String source) {
            this(placeId, name, category, address, latitude, longitude, rating, ratingCount, openNow, phone,
                    websiteUrl, mapsUrl, distanceKm, source, null);
        }

        public NearbyPlaceItem withDistanceKm(Double km) {
            return new NearbyPlaceItem(placeId, name, category, address, latitude, longitude, rating, ratingCount,
                    openNow, phone, websiteUrl, mapsUrl, km, source, openingHours);
        }

        public NearbyPlaceItem withCategory(NearbyCategory c) {
            return new NearbyPlaceItem(placeId, name, c, address, latitude, longitude, rating, ratingCount,
                    openNow, phone, websiteUrl, mapsUrl, distanceKm, source, openingHours);
        }
    }

    /**
     * source says which provider answered: "GOOGLE", "OPENSTREETMAP" (live), "OPENSTREETMAP_STORED" (the saved copy
     * of real places) or "NONE" (nothing could answer; empty list). notice carries the OpenStreetMap banner or
     * explains the fallback; it is null when Google answered.
     */
    public record NearbySearchResponse(
            List<NearbyPlaceItem> places, String source, String notice, boolean placesConfigured,
            double lat, double lng, double radiusKm, NearbyCategory category, String sort) {}

    public record NearbyCategoryOption(String value, String label) {}

    /** placesConfigured is about the server key only; the browser map key is checked by the page itself. */
    public record NearbyStatusResponse(
            boolean placesConfigured, int defaultRadiusKm, int maxRadiusKm, List<NearbyCategoryOption> categories) {}

    public record NearbyFavoriteRequest(
            @NotBlank(message = "Place id is required")
                    @Pattern(regexp = PLACE_ID_REGEX, message = "Place id is not valid") String placeId,
            @NotBlank(message = "Name is required")
                    @Size(max = 200, message = "Name must be at most 200 characters") String name,
            @NotNull(message = "Category is required") NearbyCategory category) {}

    /** place holds the current details; when they cannot be fetched detailsAvailable is false and place is null. */
    public record NearbyFavoriteResponse(
            String placeId, String name, NearbyCategory category, Instant savedAt, boolean detailsAvailable,
            NearbyPlaceItem place) {}
}
