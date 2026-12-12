package com.minecraft.backend.backups.filters;

import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Where the backups filters find things: each server's backups in its own
 * volume ({@code <backup-dir>/<server>}), and the world in the data volume.
 */
final class BackupFiles {

    /** Only the backend's own backups: nothing else in the folder can be served or restored. */
    static final Pattern NAME = Pattern.compile("world-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}\\.zip");
    static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneOffset.UTC);

    private BackupFiles() {
    }

    static Path dir(Path backupDir, Server server) {
        return backupDir.resolve(server.name());
    }

    /** The world folder's name: level-name in server.properties. */
    static String level(Server server) {
        String level = ReadProperties.parse(ReadProperties.lines(server.dataDir().resolve("server.properties")))
                .getOrDefault("level-name", "world")
                .trim();
        if (level.isEmpty()) {
            return "world";
        }
        if (level.contains("/") || level.contains("\\") || level.startsWith(".")) {
            throw ApiException.conflict("Unsupported level-name for a backup: " + level);
        }
        return level;
    }

    static Backup describe(Path file) {
        try {
            return new Backup(file.getFileName().toString(), Files.size(file),
                    Files.getLastModifiedTime(file).toInstant());
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
    }

    static void deleteTree(Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot delete " + root + ": " + e.getMessage());
        }
    }
}
