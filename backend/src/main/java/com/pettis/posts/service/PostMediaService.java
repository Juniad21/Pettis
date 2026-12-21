// Checks and saves post photos and videos.
// Feature: Pet Posts.
package com.pettis.posts.service;

import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.PostRateLimiter;
import com.pettis.common.storage.UploadFolder;
import com.pettis.posts.dto.PetPostDtos.MediaInput;
import com.pettis.posts.dto.PetPostDtos.UploadedMedia;
import com.pettis.posts.exception.PostFieldException;
import com.pettis.posts.model.PostMediaType;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

/**
 * Photo and video uploads for Pet Posts (Module 2, Pronoy). Follows PhotoStorageService (which is left unchanged
 * and stays images-only): the same Cloudinary account and app.cloudinary.* settings, the same signed upload (SHA-1
 * of the sorted params plus the API secret), and the same local ./uploads fallback when Cloudinary is not configured
 * or fails. Files go to the "{app.cloudinary.folder}/posts" folder.
 * <ul>
 *   <li>Images: JPG, PNG or WEBP, at most 8 MB.</li>
 *   <li>Videos: MP4 or WEBM, at most 25 MB.</li>
 * </ul>
 * The content type and the size are checked on the server, and the first bytes must match the declared type.
 * Videos are larger than the 8 MB multipart limit in application.properties, so the controller also accepts the file
 * as a raw request body (Content-Type = the file's type); that path is not limited by the multipart settings.
 */
@Service
public class PostMediaService {

    private static final Logger log = LoggerFactory.getLogger(PostMediaService.class);

    public static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;
    public static final long MAX_VIDEO_BYTES = 25L * 1024 * 1024;

    public static final String WRONG_TYPE = "Only JPG, PNG or WEBP photos and MP4 or WEBM videos are allowed";
    public static final String TOO_LARGE_IMAGE = "Photo is too large. Photos can be up to 8 MB.";
    public static final String TOO_LARGE_VIDEO = "Video is too large. Videos can be up to 25 MB.";
    public static final String EMPTY = "Please choose a photo or video to upload";
    public static final String NOT_MATCHING = "The file content does not match its type. Please choose a real "
            + "JPG, PNG, WEBP, MP4 or WEBM file.";
    public static final String UNKNOWN_URL = "This media was not uploaded through Pettis. Please upload the file again.";

    static final Map<String, String> IMAGE_TYPES = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    static final Map<String, String> VIDEO_TYPES = Map.of("video/mp4", "mp4", "video/webm", "webm");

    /** Cloudinary delivery transformation for post photos: keep the aspect ratio, auto quality and format. */
    private static final String OPTIMISE_IMAGE = "c_limit,w_1600,h_1600,q_auto,f_auto";

    private final AppProperties props;
    private final PostRateLimiter limiter;
    private final RestClient http = RestClient.create();

    public PostMediaService(AppProperties props, PostRateLimiter limiter) {
        this.props = props;
        this.limiter = limiter;
    }

    // ---------- upload ----------

    public UploadedMedia upload(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new PostFieldException("file", EMPTY);
        }
        try (InputStream in = file.getInputStream()) {
            return upload(userId, file.getContentType(), file.getOriginalFilename(), file.getSize(), in);
        } catch (IOException e) {
            throw new PostFieldException("file", "Could not read the uploaded file");
        }
    }

    /**
     * @param declaredSize the Content-Length or multipart size, or -1 when unknown; the real size is checked too
     */
    public UploadedMedia upload(Long userId, String contentType, String filename, long declaredSize, InputStream in) {
        String mime = normaliseType(contentType);
        PostMediaType type = typeOf(mime);
        if (declaredSize > 0) {
            checkSize(type, declaredSize);
        }
        byte[] bytes;
        try {
            bytes = in.readNBytes((int) maxBytes(type) + 1);
        } catch (IOException e) {
            throw new PostFieldException("file", "Could not read the uploaded file");
        }
        if (bytes.length == 0) {
            throw new PostFieldException("file", EMPTY);
        }
        checkSize(type, bytes.length);
        if (!matchesSignature(mime, bytes)) {
            throw new PostFieldException("file", NOT_MATCHING);
        }
        limiter.checkUpload(userId); // last, so a refused file never uses up the hourly quota

        String ext = extension(mime);
        if (props.cloudinary() != null && props.cloudinary().isConfigured()) {
            try {
                return uploadToCloudinary(bytes, filename, type, mime);
            } catch (Exception e) {
                log.warn("Cloudinary post upload failed, falling back to local storage: {}", e.getMessage());
            }
        } else {
            log.info("Cloudinary keys not set - storing post media locally");
        }
        return new UploadedMedia(type, storeLocally(bytes, ext), null, mime, bytes.length);
    }

    // ---------- checks (pure, unit tested) ----------

    /** "IMAGE/JPEG; charset=x" -> "image/jpeg"; "image/jpg" -> "image/jpeg". Null stays null. */
    public static String normaliseType(String contentType) {
        if (contentType == null) {
            return null;
        }
        String t = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return "image/jpg".equals(t) || "image/pjpeg".equals(t) ? "image/jpeg" : t;
    }

    /** IMAGE or VIDEO for an allowed (normalised) content type, otherwise a field error on "file". */
    public static PostMediaType typeOf(String mime) {
        if (mime != null && IMAGE_TYPES.containsKey(mime)) {
            return PostMediaType.IMAGE;
        }
        if (mime != null && VIDEO_TYPES.containsKey(mime)) {
            return PostMediaType.VIDEO;
        }
        throw new PostFieldException("file", WRONG_TYPE);
    }

    public static long maxBytes(PostMediaType type) {
        return type == PostMediaType.VIDEO ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
    }

    public static void checkSize(PostMediaType type, long size) {
        if (size > maxBytes(type)) {
            throw new PostFieldException(HttpStatus.PAYLOAD_TOO_LARGE,
                    Map.of("file", type == PostMediaType.VIDEO ? TOO_LARGE_VIDEO : TOO_LARGE_IMAGE));
        }
    }

    /** The first bytes must look like the declared type, so a renamed HTML or EXE file is refused. */
    public static boolean matchesSignature(String mime, byte[] b) {
        if (mime == null || b == null) {
            return false;
        }
        return switch (mime) {
            case "image/jpeg" -> b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
            case "image/png" -> startsWith(b, 0, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case "image/webp" -> startsWith(b, 0, "RIFF".getBytes(StandardCharsets.US_ASCII))
                    && startsWith(b, 8, "WEBP".getBytes(StandardCharsets.US_ASCII));
            case "video/mp4" -> startsWith(b, 4, "ftyp".getBytes(StandardCharsets.US_ASCII));
            case "video/webm" -> startsWith(b, 0, new byte[] {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3});
            default -> false;
        };
    }

    /**
     * Media in a create or update request must point at a file this server stored: the configured Cloudinary
     * account (image/ or video/ matching the type) or this backend's /uploads folder (extension matching the type).
     * A publicId, when given, must be part of the Cloudinary URL.
     */
    public void checkStoredUrl(MediaInput m, String field) {
        String url = m.url() == null ? "" : m.url().trim();
        String resource = m.type() == PostMediaType.VIDEO ? "video" : "image";
        AppProperties.Cloudinary c = props.cloudinary();
        boolean cloud = c != null && c.cloudName() != null && !c.cloudName().isBlank()
                && url.startsWith("https://res.cloudinary.com/" + c.cloudName() + "/" + resource + "/upload/");
        if (cloud) {
            if (m.publicId() != null && !m.publicId().isBlank() && !url.contains("/" + m.publicId().trim() + ".")) {
                throw new PostFieldException(field, UNKNOWN_URL);
            }
            return;
        }
        String exts = m.type() == PostMediaType.VIDEO ? "mp4|webm" : "jpg|png|webp";
        Pattern local = Pattern.compile(uploadPrefixPattern(props) + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(" + exts + ")");
        boolean noPublicId = m.publicId() == null || m.publicId().isBlank();
        if (!noPublicId || !local.matcher(url).matches()) {
            throw new PostFieldException(field, UNKNOWN_URL);
        }
    }

    /** Matches the start of any address this server's own uploads can have. */
    public static String uploadPrefixPattern(AppProperties props) {
        return PublicLinks.uploadPrefixes(props).stream().map(Pattern::quote)
                .collect(Collectors.joining("|", "(?:", ")"));
    }

    // ---------- storage ----------

    @SuppressWarnings("unchecked")
    private UploadedMedia uploadToCloudinary(byte[] bytes, String filename, PostMediaType type, String mime)
            throws Exception {
        AppProperties.Cloudinary c = props.cloudinary();
        long timestamp = Instant.now().getEpochSecond();
        String folder = c.folder() + "/posts";

        // Cloudinary signature: SHA-1 of alphabetically sorted params + api secret (same as PhotoStorageService)
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + c.apiSecret();
        String signature = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(toSign.getBytes(StandardCharsets.UTF_8)));

        String name = filename == null || filename.isBlank() ? "post." + extension(mime) : filename;
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return name;
            }
        });
        body.add("api_key", c.apiKey());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("folder", folder);
        body.add("signature", signature);

        String resource = type == PostMediaType.VIDEO ? "video" : "image";
        Map<String, Object> response = http.post()
                .uri("https://api.cloudinary.com/v1_1/{cloud}/{resource}/upload", c.cloudName(), resource)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null || response.get("secure_url") == null) {
            throw new IllegalStateException("Cloudinary returned no URL");
        }
        String url = (String) response.get("secure_url");
        if (type == PostMediaType.IMAGE) {
            url = url.replace("/upload/", "/upload/" + OPTIMISE_IMAGE + "/");
        }
        String publicId = response.get("public_id") == null ? null : response.get("public_id").toString();
        return new UploadedMedia(type, url, publicId, mime, bytes.length);
    }

    private String storeLocally(byte[] bytes, String ext) {
        try {
            return PublicLinks.upload(props, UploadFolder.save(props, bytes, ext));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the file");
        }
    }

    private static String extension(String mime) {
        String ext = IMAGE_TYPES.get(mime);
        return ext != null ? ext : VIDEO_TYPES.get(mime);
    }

    private static boolean startsWith(byte[] b, int offset, byte[] prefix) {
        if (b.length < offset + prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (b[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
