// Saves photos on Cloudinary, or in the local uploads folder.
// Feature: Shared code.
package com.pettis.common.external;

import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.UploadFieldException;
import com.pettis.common.storage.ImageBytes;
import com.pettis.common.storage.UploadFolder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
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
 * Stores pet photos on Cloudinary (signed upload + on-the-fly optimisation).
 * If Cloudinary keys are missing or the call fails, the photo is saved locally so the demo never breaks.
 * Photos are JPEG, PNG or WebP, at most 8 MB, and always come back as a full https or http address.
 */
@Service
public class PhotoStorageService {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorageService.class);
    public static final long MAX_BYTES = 8L * 1024 * 1024;
    public static final String WRONG_TYPE = "Only JPG, PNG or WEBP photos are allowed";
    public static final String TOO_LARGE = "This photo is too large. Photos can be up to 8 MB.";
    /** Cloudinary delivery transformation: square crop, face-aware, auto quality and format. */
    private static final String OPTIMISE = "c_fill,g_auto,w_600,h_600,q_auto,f_auto";

    private final AppProperties props;
    private final RestClient http = RestClient.create();

    public PhotoStorageService(AppProperties props) {
        this.props = props;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new UploadFieldException("Please choose a photo to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new UploadFieldException(HttpStatus.PAYLOAD_TOO_LARGE, TOO_LARGE);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UploadFieldException("Could not read this photo. Please try another one.");
        }
        String type = ImageBytes.sniff(bytes); // looks at the file itself, so a renamed file is refused
        if (type == null) {
            throw new UploadFieldException(WRONG_TYPE);
        }

        if (props.cloudinary().isConfigured()) {
            try {
                return uploadToCloudinary(bytes, file.getOriginalFilename());
            } catch (Exception e) {
                log.warn("Cloudinary upload failed, falling back to local storage: {}", e.getMessage());
            }
        } else {
            log.info("Cloudinary is not set up (CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET). "
                    + "Saving the photo in the local uploads folder.");
        }
        return storeLocally(bytes, ImageBytes.extension(type));
    }

    @SuppressWarnings("unchecked")
    private String uploadToCloudinary(byte[] bytes, String filename) throws Exception {
        AppProperties.Cloudinary c = props.cloudinary();
        long timestamp = Instant.now().getEpochSecond();
        String folder = c.folder();

        // Cloudinary signature: SHA-1 of alphabetically sorted params + api secret
        String toSign = "folder=" + folder + "&timestamp=" + timestamp + c.apiSecret();
        String signature = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(toSign.getBytes(StandardCharsets.UTF_8)));

        String name = filename == null ? "pet" : filename;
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

        // ===== IMPORTANT: external call to Cloudinary, stores the photo =====
        Map<String, Object> response = http.post()
                .uri("https://api.cloudinary.com/v1_1/{cloud}/image/upload", c.cloudName())
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null || response.get("secure_url") == null) {
            throw new IllegalStateException("Cloudinary returned no URL");
        }
        String url = (String) response.get("secure_url");
        return url.replace("/upload/", "/upload/" + OPTIMISE + "/");
    }

    private String storeLocally(byte[] bytes, String ext) {
        try {
            return PublicLinks.upload(props, UploadFolder.save(props, bytes, ext));
        } catch (IOException e) {
            log.warn("Could not write to the uploads folder: {}", e.getMessage());
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the photo");
        }
    }
}
