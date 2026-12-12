package com.minecraft.backend.backups.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Job;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** A backup's name → its file. Only names the backend gives its backups pass. */
@Component
public class FindBackup implements Filter<Job<String>, Job<Path>> {

    private final Path backupDir;

    public FindBackup(@Value("${minecraft.backup-dir}") Path backupDir) {
        this.backupDir = backupDir;
    }

    @Override
    public Job<Path> apply(Job<String> job) {
        String name = job.payload();
        if (name == null || !BackupFiles.NAME.matcher(name).matches()) {
            throw ApiException.badRequest("Not a backup name: " + name);
        }
        Path file = BackupFiles.dir(backupDir, job.server()).resolve(name);
        if (!Files.isRegularFile(file)) {
            throw ApiException.notFound("No backup " + name + " for " + job.server().name());
        }
        return job.with(file);
    }
}
