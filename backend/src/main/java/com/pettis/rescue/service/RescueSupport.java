// Small helpers shared by blood, volunteer, rescue and foster code.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.service;

import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.nearby.service.NearbyPlaceService;
import com.pettis.sos.service.SosPrivacy;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

/** Small pure helpers shared by the blood-donor, volunteer, rescue and foster services (Module 3, Pronoy). */
public final class RescueSupport {
    private RescueSupport() {}

    private static final Logger log = LoggerFactory.getLogger(RescueSupport.class);

    public static final String VOLUNTEERS_ONLY = "Volunteer accounts only";
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 50;
    /** Stands in for an empty id list in "in :ids" (PostgreSQL rejects "in ()"). */
    public static final List<Long> NO_IDS = List.of(-1L);

    public static void requireVolunteer(User user) {
        if (user == null || user.getRole() != AccountRole.VOLUNTEER) {
            throw new ApiException(HttpStatus.FORBIDDEN, VOLUNTEERS_ONLY);
        }
    }

    public static boolean isVolunteer(User user) {
        return user != null && user.getRole() == AccountRole.VOLUNTEER;
    }

    public static PageRequest page(Integer page, Integer size, Map<String, String> problems) {
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
            p = 0;
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
            n = DEFAULT_SIZE;
        }
        return PageRequest.of(p, n);
    }

    /** A notification problem never blocks the action that caused it. */
    public static void notifySafely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Rescue notification failed: {}", e.getMessage());
        }
    }

    public static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** "%text%" for a LIKE on a lower-cased column; wildcards are stripped from the input. "%" when blank. */
    public static String like(String s) {
        String clean = s == null ? "" : s.trim().toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", "");
        return clean.isEmpty() ? "%" : "%" + clean + "%";
    }

    public static Double round2(Double v) {
        return SosPrivacy.roundCoordinate(v);
    }

    /** Distance in km rounded to 0.1, or null when either side has no coordinates. */
    public static Double distanceKm(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) {
            return null;
        }
        return Math.round(NearbyPlaceService.haversineKm(lat1, lng1, lat2, lng2) * 10.0) / 10.0;
    }

    /** Checks an optional coordinate pair: both or neither, and in range. */
    public static void checkCoordinates(Double lat, Double lng, String latField, String lngField,
                                        Map<String, String> problems) {
        if ((lat == null) != (lng == null)) {
            problems.put(lat == null ? latField : lngField, "Give both latitude and longitude, or neither");
            return;
        }
        if (lat != null && (lat < -90 || lat > 90 || lat.isNaN())) {
            problems.put(latField, "Latitude must be between -90 and 90");
        }
        if (lng != null && (lng < -180 || lng > 180 || lng.isNaN())) {
            problems.put(lngField, "Longitude must be between -180 and 180");
        }
    }

    public static String firstName(User user) {
        return SosPrivacy.firstName(user, "A Pettis user");
    }

    public static boolean same(User a, User b) {
        return SosPrivacy.sameUser(a, b);
    }

    public static String mapLink(Double lat, Double lng) {
        return "https://www.google.com/maps?q=" + lat + "," + lng;
    }

    public static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
