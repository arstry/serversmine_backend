package com.minecraft.backend.shared;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the servers are and how to reach them (application.properties).
 *
 * @param home           one folder per server with its compose file and seeds
 * @param configDir      config volume: one {@code <server>.json} per server
 * @param dataDir        one data volume per server, mounted at {@code <dataDir>/<server>}
 * @param dockerSocket   Docker Engine socket, used to type in a server's console
 * @param commandTimeout longest a docker compose command may take (rebuilds included)
 * @param servers        the servers the backend manages
 */
@ConfigurationProperties("minecraft")
public record MinecraftSettings(
        Path home,
        Path configDir,
        Path dataDir,
        Path dockerSocket,
        Duration commandTimeout,
        Map<String, ServerSettings> servers) {

    /**
     * @param difficultyCommands console commands that change the difficulty;
     *                           {@code {level}} is replaced by the new value
     * @param addonsDir          folder of the data volume the server loads its
     *                           plugins or mods from
     * @param folders            folders of the data volume the panel may send
     *                           whole (configs, scripts); none when unset
     */
    public record ServerSettings(List<String> difficultyCommands, String addonsDir, List<String> folders) {

        public ServerSettings {
            folders = folders == null ? List.of() : List.copyOf(folders);
        }
    }
}
