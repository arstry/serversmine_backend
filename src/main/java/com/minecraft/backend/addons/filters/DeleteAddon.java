package com.minecraft.backend.addons.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import org.springframework.stereotype.Component;

/** File name → removed from the plugins or mods folder; passes the server on. */
@Component
public class DeleteAddon implements Filter<Job<String>, Server> {

    private final MinecraftSettings settings;

    public DeleteAddon(MinecraftSettings settings) {
        this.settings = settings;
    }

    @Override
    public Server apply(Job<String> job) {
        String name = ListAddons.name(job.payload());
        // unlinkat: a link is removed itself, never what it points to
        try (var dir = VolumeFiles.open(job.server().dataDir(), ListAddons.folder(settings, job.server()))) {
            if (dir == null || ListAddons.describe(dir, name) == null || !dir.delete(name)) {
                throw ApiException.notFound("No file " + job.payload());
            }
        }
        return job.server();
    }
}
