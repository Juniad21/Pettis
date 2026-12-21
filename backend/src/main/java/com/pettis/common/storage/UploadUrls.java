// Turns stored photo paths into full addresses a browser can load.
// Feature: Shared code.
package com.pettis.common.storage;

import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Files saved in this backend's local uploads folder are stored with a full link built at upload time (for example a
 * temporary tunnel address). When that address changes later, the old links stop working although the file is still
 * here. {@link #current} turns any ".../uploads/{file}" or plain "/uploads/{file}" into a full link on the current
 * media address when it is sent out, so every browser can load it. Cloudinary links ("/upload/", no s) and other
 * sites are left alone, and nothing in the database is changed.
 */
@Component
public class UploadUrls {

    private static final Pattern LOCAL_UPLOAD =
            Pattern.compile("^(?:https?://[^/]+)?/?uploads/([^/?#]+)(?:[?#].*)?$");

    /** The current media address without a trailing slash; null until Spring creates this bean (plain unit tests). */
    private static volatile String backendUrl;

    public UploadUrls(AppProperties props) {
        setBackendUrl(props == null ? null : PublicLinks.mediaBase(props));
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
        Matcher m = LOCAL_UPLOAD.matcher(storedUrl.trim());
        return m.matches() ? base + "/uploads/" + m.group(1) : storedUrl;
    }

    public static List<String> current(List<String> storedUrls) {
        return storedUrls == null ? List.of() : storedUrls.stream().map(UploadUrls::current).toList();
    }
}
