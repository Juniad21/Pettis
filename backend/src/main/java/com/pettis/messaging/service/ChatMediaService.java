// Checks and saves chat photos and videos.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.ChatUploadRateLimiter;
import com.pettis.common.storage.UploadFolder;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.messaging.dto.ChatDtos.ChatMediaUpload;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.posts.model.PostMediaType;
import com.pettis.posts.service.PostMediaService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Photo and video uploads for chat messages. A small separate class with the same pattern as PhotoStorageService and
 * PostMediaService (both left unchanged): the same app.cloudinary.* settings and signed upload, the same local
 * ./uploads fallback, files in "{app.cloudinary.folder}/chat". The type checks reuse PostMediaService's public static
 * helpers (content type, size and first-bytes signature), so the rules are identical:
 * photos JPG, PNG or WEBP up to 8 MB; videos MP4 or WEBM up to 25 MB.
 */
@Service
public class ChatMediaService {

    private static final Logger log = LoggerFactory.getLogger(ChatMediaService.class);
    private static final String OPTIMISE_IMAGE = "c_limit,w_1600,h_1600,q_auto,f_auto";
    public static final String UNKNOWN_URL = "This file was not uploaded through Pettis. Please attach it again.";

    private final AppProperties props;
    private final ChatUploadRateLimiter limiter;
    private final RestClient http = RestClient.create();

    public ChatMediaService(AppProperties props, ChatUploadRateLimiter limiter) {
        this.props = props;
        this.limiter = limiter;
    }

    /** Checks type, size and signature, then stores the file (Cloudinary, else local). */
    public ChatMediaUpload upload(Long userId, String contentType, String filename, long declaredSize, InputStream in) {
        String mime = PostMediaService.normaliseType(contentType);
        PostMediaType type;
        try {
            type = PostMediaService.typeOf(mime);
            if (declaredSize > 0) {
                PostMediaService.checkSize(type, declaredSize);
            }
        } catch (ApiException e) {
            throw field(e);
        }
        byte[] bytes;
        try {
            bytes = in.readNBytes((int) PostMediaService.maxBytes(type) + 1);
        } catch (IOException e) {
            throw new CommunityFieldException("file", "Could not read the uploaded file");
        }
        if (bytes.length == 0) {
            throw new CommunityFieldException("file", PostMediaService.EMPTY);
        }
        try {
            PostMediaService.checkSize(type, bytes.length);
        } catch (ApiException e) {
            throw field(e);
        }
        if (!PostMediaService.matchesSignature(mime, bytes)) {
            throw new CommunityFieldException("file", PostMediaService.NOT_MATCHING);
        }
        limiter.check(userId); // last, so a refused file never uses up the quota

        String ext = extension(mime);
        if (props.cloudinary() != null && props.cloudinary().isConfigured()) {
            try {
                return uploadToCloudinary(bytes, filename, type, mime);
            } catch (Exception e) {
                log.warn("Cloudinary chat upload failed, falling back to local storage: {}",
                        e.getClass().getSimpleName());
            }
        }
        return new ChatMediaUpload(type, storeLocally(bytes, ext), null, mime, bytes.length);
    }

    /**
     * A photo or video in a message must be a file this server stored: on the configured Cloudinary account
     * (image/ or video/ matching the type) or in this backend's /uploads folder (extension matching the type).
     */
    public void checkStoredUrl(ChatMessageType type, String url, String publicId) {
        String u = url == null ? "" : url.trim();
        boolean video = type == ChatMessageType.VIDEO;
        AppProperties.Cloudinary c = props.cloudinary();
        boolean cloud = c != null && c.cloudName() != null && !c.cloudName().isBlank()
                && u.startsWith("https://res.cloudinary.com/" + c.cloudName() + "/" + (video ? "video" : "image")
                        + "/upload/");
        if (cloud) {
            if (publicId != null && !publicId.isBlank() && !u.contains("/" + publicId.trim() + ".")) {
                throw new CommunityFieldException("mediaUrl", UNKNOWN_URL);
            }
            return;
        }
        String exts = video ? "mp4|webm" : "jpg|png|webp";
        Pattern local = Pattern.compile(PostMediaService.uploadPrefixPattern(props) + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(" + exts + ")");
        if ((publicId != null && !publicId.isBlank()) || !local.matcher(u).matches()) {
            throw new CommunityFieldException("mediaUrl", UNKNOWN_URL);
        }
    }

    // ---------- storage ----------

    @SuppressWarnings("unchecked")
    private ChatMediaUpload uploadToCloudinary(byte[] bytes, String filename, PostMediaType type, String mime)
            throws Exception {
        AppProperties.Cloudinary c = props.cloudinary();
        long timestamp = Instant.now().getEpochSecond();
        String folder = c.folder() + "/chat";
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + c.apiSecret();
        String signature = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(toSign.getBytes(StandardCharsets.UTF_8)));
        String name = filename == null || filename.isBlank() ? "chat." + extension(mime) : filename;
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
        return new ChatMediaUpload(type, url, publicId, mime, bytes.length);
    }

    private String storeLocally(byte[] bytes, String ext) {
        try {
            return PublicLinks.upload(props, UploadFolder.save(props, bytes, ext));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the file");
        }
    }

    private static String extension(String mime) {
        return switch (mime) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "video/mp4" -> "mp4";
            default -> "webm";
        };
    }

    /** PostMediaService throws PostFieldException; chat endpoints answer with CommunityFieldException. */
    private static CommunityFieldException field(ApiException e) {
        return new CommunityFieldException(e.getStatus(), Map.of("file", e.getMessage()));
    }
}
