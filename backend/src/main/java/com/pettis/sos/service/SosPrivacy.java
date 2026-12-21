// Hides the exact place and phone until an offer is accepted.
// Feature: Emergency SOS.
package com.pettis.sos.service;

import com.pettis.auth.model.User;
import java.util.Arrays;
import java.util.List;

/**
 * Privacy helpers for the community SOS board (pure, unit tested). What the board shows instead of the owner's
 * personal details: the first name only, an approximate area instead of the address, and coordinates rounded to
 * 2 decimals (about 1 km).
 */
public final class SosPrivacy {
    private SosPrivacy() {}

    public static final String AREA_HIDDEN = "Area not shared";
    static final int MAX_AREA_LENGTH = 80;

    // ===== IMPORTANT: privacy, the board shows the area and never the exact address =====
    /**
     * The incident address shortened to its last two comma-separated parts (only the last one when the address has
     * one or two parts, so the most specific first part is never shown), and any part containing a digit (house,
     * flat, road or postal numbers) is dropped. "House 12, Road 5, Dhanmondi, Dhaka" becomes "Dhanmondi, Dhaka".
     * Returns AREA_HIDDEN when nothing safe is left.
     */
    public static String approximateArea(String address) {
        if (address == null) {
            return AREA_HIDDEN;
        }
        List<String> parts = Arrays.stream(address.split("[,\\n;]"))
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .toList();
        if (parts.isEmpty()) {
            return AREA_HIDDEN;
        }
        int keep = parts.size() <= 2 ? 1 : 2;
        String area = String.join(", ", parts.subList(parts.size() - keep, parts.size()).stream()
                .filter(p -> p.chars().noneMatch(Character::isDigit))
                .toList());
        if (area.isBlank()) {
            return AREA_HIDDEN;
        }
        return area.length() > MAX_AREA_LENGTH ? area.substring(0, MAX_AREA_LENGTH).trim() : area;
    }

    /** Rounds to 2 decimals (about 1.1 km at the equator). */
    public static Double roundCoordinate(Double value) {
        return value == null ? null : Math.round(value * 100.0) / 100.0;
    }

    /** First word of the user's full name, or the fallback. */
    public static String firstName(User user, String fallback) {
        if (user == null || user.getFullName() == null || user.getFullName().isBlank()) {
            return fallback;
        }
        return user.getFullName().trim().split("\\s+")[0];
    }

    /** Same person, compared by id (the logged-in user and a loaded entity are different instances). */
    public static boolean sameUser(User a, User b) {
        return a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }
}
