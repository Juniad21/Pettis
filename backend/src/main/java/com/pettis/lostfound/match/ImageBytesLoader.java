// Loads the bytes of a stored photo.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.common.config.AppProperties;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.storage.ImageBytes;
import com.pettis.common.storage.UploadFolder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads a photo from the local uploads folder, or downloads it over https (Cloudinary). A report may hold any link a
 * user typed, so downloads are limited: https on the normal port, public addresses only, no redirects, about 10
 * seconds and 8 MB at most. Never throws.
 */
@Component
public class ImageBytesLoader {

    private static final Logger log = LoggerFactory.getLogger(ImageBytesLoader.class);
    private static final long MAX_BYTES = PhotoStorageService.MAX_BYTES;
    private static final int TIMEOUT_MS = 5_000;
    private static final long TOTAL_NANOS = 10_000_000_000L;
    /** The same links UploadUrls treats as a file of our own uploads folder. */
    private static final Pattern LOCAL = Pattern.compile("^(?:https?://[^/]+)?/?uploads/([^/\\\\?#]+)(?:[?#].*)?$");

    public record LoadedImage(byte[] bytes, String mime) {}

    private final AppProperties props;

    public ImageBytesLoader(AppProperties props) {
        this.props = props;
    }

    public Optional<LoadedImage> load(String photoUrl) {
        if (photoUrl == null || photoUrl.isBlank()) {
            return Optional.empty();
        }
        try {
            String url = photoUrl.trim();
            byte[] bytes = readLocal(url);
            if (bytes == null && url.startsWith("https://")) {
                bytes = download(URI.create(url));
            }
            String mime = ImageBytes.sniff(bytes);
            return mime == null ? Optional.empty() : Optional.of(new LoadedImage(bytes, mime));
        } catch (IOException | RuntimeException e) {
            log.info("Stored photo could not be loaded: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private byte[] readLocal(String url) throws IOException {
        Matcher m = LOCAL.matcher(url);
        if (!m.matches()) {
            return null;
        }
        List<Path> folders = new ArrayList<>();
        folders.add(UploadFolder.of(props));
        folders.addAll(UploadFolder.olderFolders(props));
        for (Path f : folders) {
            Path folder = f.normalize();
            Path file = folder.resolve(m.group(1)).normalize();
            if (file.startsWith(folder) && Files.isRegularFile(file) && Files.size(file) <= MAX_BYTES) {
                return Files.readAllBytes(file);
            }
        }
        return null;
    }

    // ===== IMPORTANT: downloads a link a user may have typed, so private addresses are refused =====
    private static byte[] download(URI uri) throws IOException {
        if (uri.getHost() == null || (uri.getPort() != -1 && uri.getPort() != 443) || !isPublic(uri.getHost())) {
            throw new IOException("Address not allowed");
        }
        long start = System.nanoTime();
        HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "image/jpeg, image/png, image/webp");
        try {
            if (c.getResponseCode() != 200) {
                throw new IOException("HTTP " + c.getResponseCode());
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buffer = new byte[16_384];
                for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                    out.write(buffer, 0, n);
                    if (out.size() > MAX_BYTES || System.nanoTime() - start > TOTAL_NANOS) {
                        throw new IOException("Photo too large or too slow");
                    }
                }
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static boolean isPublic(String host) throws IOException {
        for (InetAddress a : InetAddress.getAllByName(host)) {
            byte[] b = a.getAddress();
            boolean uniqueLocalV6 = b.length == 16 && (b[0] & 0xFE) == 0xFC;
            boolean carrierNat = b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64;
            if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                    || a.isMulticastAddress() || uniqueLocalV6 || carrierNat) {
                return false;
            }
        }
        return true;
    }
}
