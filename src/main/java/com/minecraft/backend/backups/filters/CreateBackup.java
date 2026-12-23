package com.minecraft.backend.backups.filters;

import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Rcon;
import com.minecraft.backend.shared.ServerRcon;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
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
        // The world is read from folders opened one inside the other, never
        // through a link, even one the running server makes during the copy
        try (var root = VolumeFiles.root(server.dataDir()); var world = root.dir(level)) {
            if (world == null) {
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
    }

    /** The world folder under its own name, through a temporary file: a half-written backup never shows. */
    private static void zip(VolumeFiles.Dir world, String level, Path dir, Path target) {
        Path temp = null;
        try {
            Files.createDirectories(dir);
            temp = Files.createTempFile(dir, ".world-", ".zip.tmp");
            try (OutputStream out = Files.newOutputStream(temp); ZipOutputStream zip = new ZipOutputStream(out)) {
                add(world, level, zip, true);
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

    /** One folder and what is in it. Folders and regular files only: a world has no links. */
    private static void add(VolumeFiles.Dir folder, String entry, ZipOutputStream zip, boolean top) throws IOException {
        zip.putNextEntry(new ZipEntry(entry + "/"));
        zip.closeEntry();
        for (String name : folder.list().stream().sorted().toList()) {
            // The running server's lock file is held open and means nothing in a copy
            if (top && name.equals("session.lock")) {
                continue;
            }
            BasicFileAttributes attributes = folder.attributes(name);
            if (attributes == null) {
                continue;
            }
            if (attributes.isDirectory()) {
                try (var sub = folder.dir(name)) {
                    if (sub != null) {
                        add(sub, entry + "/" + name, zip, false);
                    }
                }
            } else if (attributes.isRegularFile()) {
                try (InputStream in = folder.read(name)) {
                    if (in != null) {
                        zip.putNextEntry(new ZipEntry(entry + "/" + name));
                        in.transferTo(zip);
                        zip.closeEntry();
                    }
                }
            }
        }
    }
}
