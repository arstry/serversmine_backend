package com.minecraft.backend.seed;

import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.seed.filters.EnableRcon;
import com.minecraft.backend.seed.filters.SeedServer;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Server;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * On startup, for each server: resolve → fill its empty volumes from the
 * seeds in the image → turn RCON on. A server that fails is only logged.
 */
@Component
public class SeedFlow implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedFlow.class);

    private final MinecraftSettings settings;
    private final Pipeline<String, Server> pipeline;

    public SeedFlow(MinecraftSettings settings, ResolveServer resolve, SeedServer seedServer, EnableRcon enableRcon) {
        this.settings = settings;
        this.pipeline = Pipeline.from(resolve).then(seedServer).then(enableRcon);
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String name : settings.servers().keySet()) {
            try {
                pipeline.run(name);
                log.info("Volumes of {} ready", name);
            } catch (ApiException e) {
                log.warn("Cannot prepare the volumes of {}: {}", name, e.getMessage());
            }
        }
    }
}
