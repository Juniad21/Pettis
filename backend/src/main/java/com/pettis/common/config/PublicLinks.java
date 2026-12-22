// Builds every link other people open (QR, emails, pushes, photos).
// Feature: Shared code.
package com.pettis.common.config;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The one place that builds links other people open: QR codes, emails, push notifications and photo addresses.
 * Change app.public-base-url or app.media-base-url and every link follows.
 */
public final class PublicLinks {

    private PublicLinks() {}

    /** The public site address without a trailing slash ("" when nothing is configured, as in unit tests). */
    public static String base(AppProperties props) {
        if (props == null) {
            return "";
        }
        String url = clean(props.publicBaseUrl());
        return orEmpty(SiteAddress.of(url != null ? url : clean(props.frontendUrl())));
    }

    /** A page of the app, for example page(props, "/sos/12"). */
    public static String page(AppProperties props, String path) {
        String p = path == null || path.isBlank() ? "/" : path.trim();
        if (p.startsWith("http://") || p.startsWith("https://")) {
            return p;
        }
        return base(props) + (p.startsWith("/") ? p : "/" + p);
    }

    /** The page a finder sees. This exact address goes into the QR code. */
    public static String petPage(AppProperties props, String tagCode) {
        return page(props, "/pet/" + tagCode);
    }

    /** The address photos are served from, without a trailing slash. */
    public static String mediaBase(AppProperties props) {
        if (props == null) {
            return "";
        }
        String url = clean(props.mediaBaseUrl());
        return url != null ? url : orEmpty(clean(props.backendUrl()));
    }

    /** Absolute address of a file in the local uploads folder. */
    public static String upload(AppProperties props, String fileName) {
        return mediaBase(props) + "/uploads/" + fileName;
    }

    /** Every address this server's own uploads can start with (the current one and the plain backend one). */
    public static Set<String> uploadPrefixes(AppProperties props) {
        Set<String> prefixes = new LinkedHashSet<>();
        prefixes.add(mediaBase(props) + "/uploads/");
        String backend = props == null ? null : clean(props.backendUrl());
        if (backend != null) {
            prefixes.add(backend + "/uploads/");
        }
        prefixes.remove("/uploads/");
        return prefixes;
    }

    public static boolean isOwnUpload(AppProperties props, String url) {
        return url != null && uploadPrefixes(props).stream().anyMatch(url::startsWith);
    }

    /** Opens the place in Google Maps (no key needed). */
    public static String map(double latitude, double longitude) {
        return "https://www.google.com/maps?q=" + latitude + "," + longitude;
    }

    private static String clean(String url) {
        return url == null || url.isBlank() ? null : url.trim().replaceAll("/+$", "");
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
