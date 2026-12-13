package com.pettis.service;

import com.pettis.config.AppProperties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Files saved in this backend's local ./uploads folder are stored with a full link built from BACKEND_URL at upload
 * time (for example a temporary Cloudflare tunnel address). When BACKEND_URL changes later, those old links stop
 * working although the file is still here. {@link #current} rewrites any ".../uploads/{file}" link to the current
 * BACKEND_URL when it is sent out. Cloudinary links ("/upload/", no s) and other sites are left alone, and nothing in
 * the database is changed.
 */
@Component
public class UploadUrls {

    private static final Pattern LOCAL_UPLOAD = Pattern.compile("^https?://[^/]+/uploads/([^/?#]+)$");

    /** The current BACKEND_URL without a trailing slash; null until Spring creates this bean (plain unit tests). */
    private static volatile String backendUrl;

    public UploadUrls(AppProperties props) {
        setBackendUrl(props == null ? null : props.backendUrl());
    }

    static void setBackendUrl(String url) {
        backendUrl = url == null || url.isBlank() ? null : url.trim().replaceAll("/+$", "");
    }

    /** The link to use now for a stored link (unchanged unless it points at a file in this backend's uploads). */
    public static String current(String storedUrl) {
        String base = backendUrl;
        if (storedUrl == null || base == null) {
            return storedUrl;
        }
        Matcher m = LOCAL_UPLOAD.matcher(storedUrl);
        return m.matches() ? base + "/uploads/" + m.group(1) : storedUrl;
    }
}
