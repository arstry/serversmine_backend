package com.minecraft.backend.addons.filters;

import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonUpload;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import java.io.IOException;
import org.springframework.stereotype.Component;

/**
 * Upload → stored in the plugins or mods folder, owned by the server's user.
 * A new file may not take an existing name; a replacement needs the file it
 * replaces, which goes away when the new one has another name. The folder is
 * reached without following links, even with the server running.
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
        String name = ListAddons.name(upload.fileName());
        String replaced = upload.replaces() == null ? null : ListAddons.name(upload.replaces());
        String folder = ListAddons.folder(settings, job.server());
        var owner = readConfig.apply(job.server());

        try (var root = VolumeFiles.root(job.server().dataDir()); var dir = root.dirOrCreate(folder)) {
            if (replaced != null && ListAddons.describe(dir, replaced) == null) {
                throw ApiException.notFound("No file " + upload.replaces() + " to replace");
            }
            if (!name.equals(replaced) && dir.attributes(name) != null) {
                throw ApiException.conflict(upload.fileName() + " already exists: replace it instead");
            }
            dir.write(name, upload.content().getInputStream(), owner);
            if (replaced != null && !replaced.equals(name)) {
                dir.delete(replaced);
            }
            root.adopt(folder, owner);
            return ListAddons.describe(dir, name);
        } catch (IOException e) {
            throw ApiException.failed("Cannot store " + upload.fileName() + ": " + e.getMessage());
        }
    }
}
