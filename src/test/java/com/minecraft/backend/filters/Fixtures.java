package com.minecraft.backend.filters;

import com.minecraft.backend.messages.Server;
import com.minecraft.backend.settings.MinecraftSettings;
import com.minecraft.backend.settings.MinecraftSettings.ServerSettings;
import com.minecraft.backend.support.CommandRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tools.jackson.databind.json.JsonMapper;

/** A server laid out in a temp dir like in the backend container. */
final class Fixtures {

    static final JsonMapper JSON = JsonMapper.builder().build();

    static final String CONFIG = """
            {
              "build": { "JAVA_VERSION": "25", "PAPER_VERSION": "26.3" },
              "env": { "PUID": "%s", "PGID": "%s", "HOST_PORT": "25565" }
            }
            """;

    final Path root;
    final MinecraftSettings settings;
    final Server server;

    Fixtures(Path root) throws IOException {
        this.root = root;
        this.settings = new MinecraftSettings(
                root.resolve("home"), root.resolve("config"), root.resolve("data"),
                root.resolve("docker.sock"), Duration.ofSeconds(5),
                Map.of("paper", new ServerSettings(List.of(
                        "execute in minecraft:overworld run difficulty {level}",
                        "execute in minecraft:the_end run difficulty {level}"))));
        this.server = new ResolveServer(settings).apply("paper");
        // Own ids, so adopting the files works without root
        String uid = Files.getAttribute(root, "unix:uid").toString();
        String gid = Files.getAttribute(root, "unix:gid").toString();
        Files.createDirectories(server.home().resolve("args"));
        Files.writeString(server.home().resolve("config.json"), CONFIG.formatted(uid, gid));
        Files.writeString(server.home().resolve("docker-compose.yml"), "services: {}\n");
        Files.writeString(server.home().resolve("args/world.properties"), "# World\ndifficulty=easy\n");
    }

    ReadConfig readConfig() {
        return new ReadConfig(JSON);
    }

    Fixtures seeded() {
        new SeedServer(readConfig()).apply(server);
        return this;
    }

    /** Records each command and answers it with the given function. */
    static final class FakeRunner implements CommandRunner {

        final List<List<String>> commands = new ArrayList<>();
        final List<Map<String, String>> envs = new ArrayList<>();
        private final Function<List<String>, CommandResult> answer;

        FakeRunner(Function<List<String>, CommandResult> answer) {
            this.answer = answer;
        }

        @Override
        public CommandResult run(List<String> command, Map<String, String> env) {
            commands.add(command);
            envs.add(env);
            return answer.apply(command);
        }
    }
}
