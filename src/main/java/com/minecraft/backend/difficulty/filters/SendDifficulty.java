package com.minecraft.backend.difficulty.filters;

import com.minecraft.backend.difficulty.messages.DifficultyResult;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.DockerConsole;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.status.filters.ReadStatus;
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
