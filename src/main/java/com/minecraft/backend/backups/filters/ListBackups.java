package com.minecraft.backend.backups.filters;

import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Server → its world backups, newest first. */
@Component
public class ListBackups implements Filter<Server, List<Backup>> {

    private final Path backupDir;

    public ListBackups(@Value("${minecraft.backup-dir}") Path backupDir) {
        this.backupDir = backupDir;
    }

    @Override
    public List<Backup> apply(Server server) {
        Path dir = BackupFiles.dir(backupDir, server);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(file -> BackupFiles.NAME.matcher(file.getFileName().toString()).matches())
                    .map(BackupFiles::describe)
                    .sorted(Comparator.comparing(Backup::name).reversed())
                    .toList();
        } catch (IOException e) {
            throw ApiException.failed("Cannot list " + dir + ": " + e.getMessage());
        }
    }
}
