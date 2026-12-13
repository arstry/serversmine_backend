package com.minecraft.backend.backups.filters;

import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Rcon;
import com.minecraft.backend.shared.ServerRcon;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Server → a new version of its world, zipped into its backup volume. While
 * the server runs, it stops saving and writes everything to disk first (over
 * RCON), so the copy is consistent; saving resumes afterwards.
 */
@Component
public class CreateBackup implements Filter<Server, Backup> {

    private final Path backupDir;
    private final ReadStatus readStatus;
    private final Rcon rcon;

    public CreateBackup(@Value("${minecraft.backup-dir}") Path backupDir, ReadStatus readStatus, Rcon rcon) {
        this.backupDir = backupDir;
        this.readStatus = readStatus;
        this.rcon = rcon;
    }

    @Override
    public Backup apply(Server server) {
        String level = BackupFiles.level(server);
        Path world = server.inData(level);
        if (!Files.isDirectory(world)) {
            throw ApiException.conflict("No world to back up yet: start " + server.name() + " once to create it");
        }
        Path dir = BackupFiles.dir(backupDir, server);
        Path target = dir.resolve("world-" + BackupFiles.STAMP.format(Instant.now()) + ".zip");
        if (Files.exists(target)) {
            throw ApiException.conflict("A backup was just made: try again in a second");
        }
        boolean running = readStatus.apply(server).running();
        if (running) {
            ServerRcon.command(rcon, server, "save-off");
        }
        try {
            if (running) {
                ServerRcon.command(rcon, server, "save-all flush");
            }
            zip(world, level, dir, target);
        } finally {
            if (running) {
                ServerRcon.command(rcon, server, "save-on");
            }
        }
        return BackupFiles.describe(target);
    }

    /** The world folder under its own name, through a temporary file: a half-written backup never shows. */
    private static void zip(Path world, String level, Path dir, Path target) {
        Path temp = null;
        try {
            Files.createDirectories(dir);
            temp = Files.createTempFile(dir, ".world-", ".zip.tmp");
            try (OutputStream out = Files.newOutputStream(temp);
                    ZipOutputStream zip = new ZipOutputStream(out);
                    Stream<Path> paths = Files.walk(world)) {
                for (Path path : paths.toList()) {
                    String relative = world.relativize(path).toString().replace('\\', '/');
                    // The running server's lock file is held open and means nothing in a copy;
                    // a world has no links, and one could lead to the backend's own files
                    if (relative.equals("session.lock") || Files.isSymbolicLink(path)) {
                        continue;
                    }
                    String name = level + (relative.isEmpty() ? "" : "/" + relative);
                    if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                        zip.putNextEntry(new ZipEntry(name + "/"));
                    } else {
                        zip.putNextEntry(new ZipEntry(name));
                        Files.copy(path, zip);
                    }
                    zip.closeEntry();
                }
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw ApiException.failed("Cannot write the backup " + target + ": " + e.getMessage());
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // Left behind as a hidden file, never listed
                }
            }
        }
    }
}
