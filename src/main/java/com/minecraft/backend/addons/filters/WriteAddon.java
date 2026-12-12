package com.minecraft.backend.addons.filters;

import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonUpload;
import com.minecraft.backend.config.messages.ServerConfig;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.stereotype.Component;

/**
 * Upload → stored in the plugins or mods folder, owned by the server's user.
 * A new file may not take an existing name; a replacement needs the file it
 * replaces, which goes away when the new one has another name.
 */
@Component
public class WriteAddon implements Filter<Job<AddonUpload>, Addon> {

    private final MinecraftSettings settings;
    private final ReadConfig readConfig;

    public WriteAddon(MinecraftSettings settings, ReadConfig readConfig) {
        this.settings = settings;
        this.readConfig = readConfig;
    }

    @Override
    public Addon apply(Job<AddonUpload> job) {
        AddonUpload upload = job.payload();
        Path target = ListAddons.file(settings, job.server(), upload.fileName());
        Path replaced = upload.replaces() == null ? null : ListAddons.file(settings, job.server(), upload.replaces());

        if (replaced != null && !Files.isRegularFile(replaced)) {
            throw ApiException.notFound("No file " + upload.replaces() + " to replace");
        }
        if (!target.equals(replaced) && Files.exists(target)) {
            throw ApiException.conflict(upload.fileName() + " already exists: replace it instead");
        }

        try {
            DataFiles.write(target, upload.content().getInputStream());
            if (replaced != null && !replaced.equals(target)) {
                Files.delete(replaced);
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot store " + upload.fileName() + ": " + e.getMessage());
        }
        ServerConfig config = readConfig.apply(job.server());
        DataFiles.adopt(target.getParent(), config);
        DataFiles.adopt(target, config);
        return ListAddons.describe(target);
    }
}
