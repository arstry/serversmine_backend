package com.minecraft.backend.seed.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Fills empty volumes from the seeds in the image: config.json into the config
 * volume, args/ into the data volume. What already exists is never replaced.
 */
@Component
public class SeedServer implements Filter<Server, Server> {

    private final ReadConfig readConfig;

    public SeedServer(ReadConfig readConfig) {
        this.readConfig = readConfig;
    }

    @Override
    public Server apply(Server server) {
        try {
            copyIfMissing(server.home().resolve("config.json"), server.configFile());
            var config = readConfig.apply(server);

            Files.createDirectories(server.dataDir());
            DataFiles.adopt(server.dataDir(), config);
            Path seeds = server.home().resolve("args");
            if (Files.isDirectory(seeds)) {
                List<Path> files;
                try (Stream<Path> listing = Files.list(seeds)) {
                    files = listing.filter(Files::isRegularFile).toList();
                }
                for (Path seed : files) {
                    Path target = server.dataDir().resolve(seed.getFileName().toString());
                    if (copyIfMissing(seed, target)) {
                        DataFiles.adopt(target, config);
                    }
                }
            }
            return server;
        } catch (IOException e) {
            throw ApiException.failed("Cannot seed " + server.name() + ": " + e.getMessage());
        }
    }

    private static boolean copyIfMissing(Path source, Path target) throws IOException {
        if (Files.exists(target)) {
            return false;
        }
        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.copy(source, target);
        return true;
    }
}
