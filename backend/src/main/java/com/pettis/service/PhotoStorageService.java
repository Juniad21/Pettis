package com.pettis.service;

import com.pettis.config.AppProperties;
import com.pettis.exception.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores pet photos on Cloudinary (signed upload + on-the-fly optimisation).
 * If Cloudinary keys are missing or the call fails, the photo is saved locally so the demo never breaks.
 */
@Service
public class PhotoStorageService {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorageService.class);
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/gif", "gif");
    /** Cloudinary delivery transformation: square crop, face-aware, auto quality and format. */
    private static final String OPTIMISE = "c_fill,g_auto,w_600,h_600,q_auto,f_auto";

    private final AppProperties props;
    private final RestClient http = RestClient.create();

    public PhotoStorageService(AppProperties props) {
        this.props = props;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload");
        }
        String type = file.getContentType();
        if (type == null || !EXTENSIONS.containsKey(type.toLowerCase())) {
            throw ApiException.badRequest("Only JPG, PNG, WEBP or GIF images are allowed");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read the uploaded file");
        }

        if (props.cloudinary().isConfigured()) {
            try {
                return uploadToCloudinary(bytes, file.getOriginalFilename());
            } catch (Exception e) {
                log.warn("Cloudinary upload failed, falling back to local storage: {}", e.getMessage());
            }
        } else {
            log.info("Cloudinary keys not set - storing photo locally");
        }
        return storeLocally(bytes, EXTENSIONS.get(type.toLowerCase()));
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
            Path dir = Path.of(props.upload().dir()).toAbsolutePath();
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + "." + ext;
            Files.write(dir.resolve(name), bytes);
            return props.backendUrl() + "/uploads/" + name;
        } catch (IOException e) {
            throw new ApiException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not save the photo");
        }
    }
}
