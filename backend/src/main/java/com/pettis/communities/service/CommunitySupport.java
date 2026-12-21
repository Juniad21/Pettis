// Small helpers shared by communities and messages.
// Feature: Communities.
package com.pettis.communities.service;

import com.pettis.auth.model.User;
import com.pettis.communities.dto.CommunityDtos.UserRef;
import com.pettis.communities.exception.CommunityFieldException;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

/** Small helpers shared by the Communities, Discussions and Messaging services. */
public final class CommunitySupport {
    private CommunitySupport() {}

    public static final String REMOVED = "[removed]";
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_SEARCH = 100;

    /** Users are compared by id (the principal and the fetched entity are different objects). */
    public static boolean sameUser(User a, User b) {
        return a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }

    /** The only way a user leaves these services: id and display name. Null for a deleted account. */
    public static UserRef userRef(User u) {
        return u == null ? null : new UserRef(u.getId(), u.getFullName());
    }

    /** "%text%" in lower case with LIKE wildcards escaped, or "%" for no filter. */
    public static String likePattern(String q) {
        if (q == null || q.isBlank()) {
            return "%";
        }
        String escaped = q.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** "Dog Lovers  Bangladesh!" -> "dog-lovers-bangladesh". Empty when the name has no letters or digits. */
    public static String slugify(String name) {
        if (name == null) {
            return "";
        }
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return slug.length() > 80 ? slug.substring(0, 80).replaceAll("-+$", "") : slug;
    }

    /** Trims and collapses inner whitespace; null stays null. */
    public static String clean(String s) {
        return s == null ? null : s.trim().replaceAll("\\s+", " ");
    }

    /** Trims; blank becomes null. Keeps line breaks (for bodies). */
    public static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** First n characters of text (one line), with an ellipsis when cut. */
    public static String preview(String text, int n) {
        if (text == null) {
            return null;
        }
        String one = text.replaceAll("\\s+", " ").trim();
        return one.length() <= n ? one : one.substring(0, n - 1).trim() + "…";
    }

    /** Rows of [id, count] into a map. */
    public static Map<Long, Long> countMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] r : rows) {
            map.put((Long) r[0], ((Number) r[1]).longValue());
        }
        return map;
    }

    /** Validates page and size (and the optional search text) the same way for every list. */
    public static PageRequest pageRequest(Integer page, Integer size, String q) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_PAGE_SIZE : size;
        if (q != null && q.length() > MAX_SEARCH) {
            problems.put("q", "Search must be at most " + MAX_SEARCH + " characters");
        }
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_PAGE_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!problems.isEmpty()) {
            throw new CommunityFieldException(HttpStatus.BAD_REQUEST, problems);
        }
        return PageRequest.of(p, n);
    }
}
