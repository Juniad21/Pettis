// Finds the folder for uploaded files when Cloudinary is off.
// Feature: Shared code.
package com.pettis.common.storage;

import com.pettis.common.config.AppProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Where uploaded files live when Cloudinary is not used. "uploads" used to mean "next to wherever the backend was
 * started", so photos vanished when it was started from another folder. Now it is always backend/uploads in the
 * project (or exactly UPLOAD_DIR when that is a full path).
 */
public final class UploadFolder {

    private UploadFolder() {}

    public static Path of(AppProperties props) {
        Path dir = Path.of(configured(props));
        if (dir.isAbsolute()) {
            return dir;
        }
        Path here = Path.of("").toAbsolutePath();
        if (!Files.exists(here.resolve("pom.xml")) && Files.exists(here.resolve("backend").resolve("pom.xml"))) {
            return here.resolve("backend").resolve(dir).normalize(); // started from the project folder
        }
        return here.resolve(dir).normalize();
    }

    /** Places earlier versions may have written to. */
    public static Set<Path> olderFolders(AppProperties props) {
        Set<Path> folders = new LinkedHashSet<>();
        Path dir = Path.of(configured(props));
        if (!dir.isAbsolute()) {
            Path here = Path.of("").toAbsolutePath();
            folders.add(here.resolve(dir).normalize());
            folders.add(here.resolve("backend").resolve(dir).normalize());
            if (here.getParent() != null) {
                folders.add(here.getParent().resolve(dir).normalize());
            }
        }
        folders.remove(of(props));
        return folders;
    }

    /** Saves the bytes under a new random name and returns that name. */
    public static String save(AppProperties props, byte[] bytes, String extension) throws IOException {
        Path dir = of(props);
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + "." + extension;
        Files.write(dir.resolve(name), bytes);
        return name;
    }

    private static String configured(AppProperties props) {
        boolean missing = props == null || props.upload() == null || props.upload().dir() == null
                || props.upload().dir().isBlank();
        return missing ? "uploads" : props.upload().dir().trim();
    }
}
