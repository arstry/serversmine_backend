package com.minecraft.backend.addons.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        Path file = ListAddons.file(settings, job.server(), job.payload());
        try {
            if (!Files.deleteIfExists(file)) {
                throw ApiException.notFound("No file " + job.payload());
            }
        } catch (IOException e) {
            throw ApiException.failed("Cannot delete " + job.payload() + ": " + e.getMessage());
        }
        return job.server();
    }
}
