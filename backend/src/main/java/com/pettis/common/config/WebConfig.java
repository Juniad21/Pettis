// Cross-origin rules and the /uploads/** photo folder.
// Feature: Shared code.
package com.pettis.common.config;

import com.pettis.common.storage.UploadFolder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves locally stored photos at /uploads/** (used only when Cloudinary is not configured). Older files may sit in
 * another folder because the backend was once started from a different place, so those folders are searched too.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties props;

    public WebConfig(AppProperties props) {
        this.props = props;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path main = UploadFolder.of(props);
        try {
            Files.createDirectories(main); // must exist so the file: URL gets its trailing slash
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create upload directory " + main, e);
        }
        Set<String> locations = new LinkedHashSet<>();
        locations.add(location(main));
        for (Path older : UploadFolder.olderFolders(props)) {
            if (Files.isDirectory(older)) {
                locations.add(location(older));
            }
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(locations.toArray(String[]::new))
                .setCacheControl(CacheControl.maxAge(java.time.Duration.ofDays(7)).cachePublic());
    }

    private static String location(Path dir) {
        String url = dir.toUri().toString();
        return url.endsWith("/") ? url : url + "/";
    }
}
