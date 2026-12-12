package com.minecraft.backend.difficulty;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.difficulty.filters.SendDifficulty;
import com.minecraft.backend.difficulty.filters.ValidateDifficulty;
import com.minecraft.backend.difficulty.messages.DifficultyResult;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Request;
import com.minecraft.backend.status.filters.ReadStatus;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DifficultyFiltersTest {

    @TempDir
    Path root;

    @Test
    void typesTheServersCommandsWhenItIsRunning() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        List<String> typed = new ArrayList<>();
        var send = new SendDifficulty(fx.settings, status(fx, "running"), (container, lines) -> typed.addAll(lines));

        DifficultyResult result = send.apply(new Job<>(fx.server, "hard"));

        assertThat(result).isEqualTo(new DifficultyResult("hard", true));
        assertThat(typed).containsExactly(
                "execute in minecraft:overworld run difficulty hard",
                "execute in minecraft:the_end run difficulty hard");
    }

    @Test
    void leavesItForTheNextStartWhenTheServerIsStopped() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var send = new SendDifficulty(fx.settings, status(fx, "exited"), (container, lines) -> {
            throw new AssertionError("must not type in a stopped server");
        });

        assertThat(send.apply(new Job<>(fx.server, "hard"))).isEqualTo(new DifficultyResult("hard", false));
    }

    @Test
    void acceptsOnlyMinecraftLevels() {
        assertThat(new ValidateDifficulty().apply(new Request<>("paper", " HARD ")).payload()).isEqualTo("hard");
        assertThatThrownBy(() -> new ValidateDifficulty().apply(new Request<>("paper", "insane")))
                .isInstanceOf(ApiException.class);
    }

    private static ReadStatus status(Fixtures fx, String state) {
        var runner = new Fixtures.FakeRunner(command ->
                new CommandResult(0, "{\"State\":\"" + state + "\",\"Status\":\"\"}", ""));
        return new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON);
    }
}
