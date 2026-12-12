package com.minecraft.backend.pipelines;

import com.minecraft.backend.filters.ResolveServer;
import com.minecraft.backend.filters.SeedServer;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.settings.MinecraftSettings;
import com.minecraft.backend.support.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fills empty volumes before the first request; a server that fails is only logged. */
@Component
public class SeedOnStartup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedOnStartup.class);

    private final MinecraftSettings settings;
    private final Pipeline<String, ?> seed;

    public SeedOnStartup(MinecraftSettings settings, ResolveServer resolve, SeedServer seedServer) {
        this.settings = settings;
        this.seed = Pipeline.from(resolve).then(seedServer);
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String name : settings.servers().keySet()) {
            try {
                seed.run(name);
                log.info("Volumes of {} ready", name);
            } catch (ApiException e) {
                log.warn("Cannot prepare the volumes of {}: {}", name, e.getMessage());
            }
        }
    }
}
