package com.minecraft.backend.shared.filters;

import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.CommandRunner;
import com.minecraft.backend.shared.messages.Server;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Runs docker compose on a server's compose file with its config.json in the
 * environment: compose reads every value from there.
 */
@Component
public class Compose {

    private final ReadConfig readConfig;
    private final CommandRunner runner;

    public Compose(ReadConfig readConfig, CommandRunner runner) {
        this.readConfig = readConfig;
        this.runner = runner;
    }

    public CommandResult run(Server server, List<String> args) {
        List<String> command = new ArrayList<>(List.of(
                "docker", "compose",
                "--project-name", "minecraft-" + server.name(),
                "--file", server.home().resolve("docker-compose.yml").toString()));
        command.addAll(args);
        CommandResult result = runner.run(command, readConfig.apply(server).all());
        if (!result.ok()) {
            throw ApiException.failed("docker compose " + String.join(" ", args) + " failed for "
                    + server.name() + ": " + result.stderr().strip());
        }
        return result;
    }
}
