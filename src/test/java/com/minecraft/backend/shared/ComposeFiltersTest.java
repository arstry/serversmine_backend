package com.minecraft.backend.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.lifecycle.filters.RunCompose;
import com.minecraft.backend.lifecycle.messages.Action;
import com.minecraft.backend.logs.filters.ReadLogs;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.status.filters.ReadStatus;
import com.minecraft.backend.status.messages.ServerStatus;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ComposeFiltersTest {

    @TempDir
    Path root;

    @Test
    void runsTheActionOnTheServersComposeFileWithItsConfigInTheEnvironment() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "", ""));

        new RunCompose(new Compose(fx.readConfig(), runner)).apply(new Job<>(fx.server, Action.REBUILD));

        assertThat(runner.commands.getFirst()).containsExactly(
                "docker", "compose", "--project-name", "minecraft-paper",
                "--file", fx.server.home().resolve("docker-compose.yml").toString(),
                "up", "-d", "--build", "paper");
        assertThat(runner.envs.getFirst()).containsEntry("PAPER_VERSION", "26.3").containsEntry("HOST_PORT", "25565");
    }

    @Test
    void readsTheContainerStateFromComposePs() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0,
                "{\"Name\":\"paper\",\"State\":\"running\",\"Status\":\"Up 2 minutes\"}\n", ""));

        ServerStatus status = new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON).apply(fx.server);

        assertThat(status).isEqualTo(new ServerStatus("paper", "running", "Up 2 minutes"));
        assertThat(status.running()).isTrue();
    }

    @Test
    void reportsAbsentWhenThereIsNoContainer() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "", ""));

        assertThat(new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON).apply(fx.server).state())
                .isEqualTo(ServerStatus.ABSENT);
    }

    @Test
    void returnsTheLastLogLines() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "one\ntwo\n", ""));

        List<String> lines = new ReadLogs(new Compose(fx.readConfig(), runner)).apply(new Job<>(fx.server, 2));

        assertThat(lines).containsExactly("one", "two");
        assertThat(runner.commands.getFirst()).endsWith("logs", "--no-color", "--no-log-prefix", "--tail", "2", "paper");
    }

    @Test
    void turnsAFailedComposeCommandIntoAnError() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(1, "", "no such image"));

        assertThatThrownBy(() -> new RunCompose(new Compose(fx.readConfig(), runner))
                .apply(new Job<>(fx.server, Action.START)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("no such image");
    }
}
