package com.minecraft.backend.shared;

import com.minecraft.backend.config.messages.ServerConfig;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** File writes into the volumes: atomic, and owned by the server's user. */
public final class DataFiles {

    private static final Logger log = LoggerFactory.getLogger(DataFiles.class);

    private DataFiles() {
    }

    /** Writes through a temporary file, so a reader never sees half a file. */
    public static void write(Path target, String content) {
        try {
            Files.createDirectories(target.toAbsolutePath().getParent());
            Path temp = Files.createTempFile(target.toAbsolutePath().getParent(), "." + target.getFileName(), ".tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw ApiException.failed("Cannot write " + target + ": " + e.getMessage());
        }
    }

    /** The same, for binary content such as an uploaded jar. */
    public static void write(Path target, InputStream content) {
        Path dir = target.toAbsolutePath().getParent();
        try {
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, "." + target.getFileName(), ".tmp");
            try (content) {
                Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot write " + target + ": " + e.getMessage());
        }
    }

    /**
     * Gives the file to the PUID/PGID the server runs with (its "env"), so the
     * server can still change what the backend wrote. Skipped when the backend
     * may not change owners, e.g. when it does not run as root.
     */
    public static void adopt(Path path, ServerConfig config) {
        Integer uid = number(config.env().get("PUID"));
        Integer gid = number(config.env().get("PGID"));
        try {
            if (uid != null && !uid.equals(Files.getAttribute(path, "unix:uid", LinkOption.NOFOLLOW_LINKS))) {
                Files.setAttribute(path, "unix:uid", uid, LinkOption.NOFOLLOW_LINKS);
            }
            if (gid != null && !gid.equals(Files.getAttribute(path, "unix:gid", LinkOption.NOFOLLOW_LINKS))) {
                Files.setAttribute(path, "unix:gid", gid, LinkOption.NOFOLLOW_LINKS);
            }
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            log.debug("Kept the owner of {}: {}", path, e.getMessage());
        }
    }

    /** A numeric id from the server's env (PUID, PGID), or null when unset or not a number. */
    static Integer number(String value) {
        try {
            return value == null || value.isBlank() ? null : Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
