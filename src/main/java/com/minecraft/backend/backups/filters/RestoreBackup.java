package com.minecraft.backend.backups.filters;

import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.config.messages.ServerConfig;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/**
 * A backup → the server's current world, replaced by it. Only with the server
 * stopped: a running server keeps the world open and would write over it.
 * The backup is unpacked beside the world first, so a broken zip leaves the
 * current world as it was.
 */
@Component
public class RestoreBackup implements Filter<Job<Path>, Backup> {

    private final ReadStatus readStatus;
    private final ReadConfig readConfig;

    public RestoreBackup(ReadStatus readStatus, ReadConfig readConfig) {
        this.readStatus = readStatus;
        this.readConfig = readConfig;
    }

    @Override
    public Backup apply(Job<Path> job) {
        Server server = job.server();
        if (readStatus.apply(server).running()) {
            throw ApiException.conflict("Stop " + server.name() + " before restoring a backup: it keeps the world open");
        }
        Path data = server.inData(".");
        Path world = server.inData(BackupFiles.level(server));
        // Random names, made by the backend: nothing the server put in its volume beforehand
        Path replaced = data.resolve(".replaced-" + UUID.randomUUID());
        Path unpacked = null;
        try {
            unpacked = Files.createTempDirectory(data, ".restore-");
            Path restored = unzip(job.payload(), unpacked);
            ServerConfig config = readConfig.apply(server);
            try (Stream<Path> paths = Files.walk(restored)) {
                paths.forEach(path -> DataFiles.adopt(path, config));
            }
            boolean hadWorld = Files.exists(world);
            if (hadWorld) {
                Files.move(world, replaced);
            }
            try {
                Files.move(restored, world);
            } catch (IOException e) {
                if (hadWorld) {
                    Files.move(replaced, world);
                }
                throw e;
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot restore " + job.payload().getFileName() + ": " + e.getMessage());
        } finally {
            if (unpacked != null) {
                BackupFiles.deleteTree(unpacked);
            }
            BackupFiles.deleteTree(replaced);
        }
        return BackupFiles.describe(job.payload());
    }

    /** Unpacks the zip and returns its one top folder: the world, under the name it had. */
    private static Path unzip(Path zipFile, Path into) throws IOException {
        Set<String> tops = new HashSet<>();
        try (InputStream in = Files.newInputStream(zipFile); ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                Path path = into.resolve(entry.getName()).normalize();
                // Entries such as ../../server.properties stay out
                if (!path.startsWith(into) || path.equals(into)) {
                    throw ApiException.badRequest("Not a world backup: unexpected entry " + entry.getName());
                }
                tops.add(into.relativize(path).getName(0).toString());
                if (entry.isDirectory()) {
                    Files.createDirectories(path);
                } else {
                    Files.createDirectories(path.getParent());
                    Files.copy(zip, path);
                }
            }
        }
        if (tops.size() != 1 || !Files.isDirectory(into.resolve(tops.iterator().next()))) {
            throw ApiException.badRequest("Not a world backup: it should hold one world folder");
        }
        return into.resolve(tops.iterator().next());
    }
}
