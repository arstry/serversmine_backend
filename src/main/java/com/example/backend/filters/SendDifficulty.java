package com.example.backend.filters;

import com.example.backend.messages.DifficultyResult;
import com.example.backend.messages.Job;
import com.example.backend.pipeline.Filter;
import com.example.backend.settings.MinecraftSettings;
import com.example.backend.support.DockerConsole;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Level → typed in the server's console when it is running, with the commands
 * its settings list; otherwise the saved world.properties applies on next start.
 */
@Component
public class SendDifficulty implements Filter<Job<String>, DifficultyResult> {

    private final MinecraftSettings settings;
    private final ReadStatus readStatus;
    private final DockerConsole console;

    public SendDifficulty(MinecraftSettings settings, ReadStatus readStatus, DockerConsole console) {
        this.settings = settings;
        this.readStatus = readStatus;
        this.console = console;
    }

    @Override
    public DifficultyResult apply(Job<String> job) {
        String level = job.payload();
        if (!readStatus.apply(job.server()).running()) {
            return new DifficultyResult(level, false);
        }
        List<String> commands = settings.servers().get(job.server().name()).difficultyCommands().stream()
                .map(command -> command.replace("{level}", level))
                .toList();
        console.send(job.server().name(), commands);
        return new DifficultyResult(level, true);
    }
}
