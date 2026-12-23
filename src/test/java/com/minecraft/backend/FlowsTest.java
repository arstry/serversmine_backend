package com.minecraft.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minecraft.backend.addons.AddonsFlow;
import com.minecraft.backend.addons.filters.DeleteAddon;
import com.minecraft.backend.addons.filters.ListAddons;
import com.minecraft.backend.addons.filters.WriteAddon;
import com.minecraft.backend.backups.BackupsFlow;
import com.minecraft.backend.backups.filters.CreateBackup;
import com.minecraft.backend.backups.filters.FindBackup;
import com.minecraft.backend.backups.filters.ListBackups;
import com.minecraft.backend.backups.filters.RestoreBackup;
import com.minecraft.backend.config.ConfigFlow;
import com.minecraft.backend.config.filters.MergeConfig;
import com.minecraft.backend.config.filters.WriteConfig;
import com.minecraft.backend.difficulty.DifficultyFlow;
import com.minecraft.backend.difficulty.filters.SendDifficulty;
import com.minecraft.backend.difficulty.filters.ValidateDifficulty;
import com.minecraft.backend.folders.FoldersFlow;
import com.minecraft.backend.folders.filters.ListFolders;
import com.minecraft.backend.folders.filters.WriteFolder;
import com.minecraft.backend.host.HostFiltersTest;
import com.minecraft.backend.host.HostFlow;
import com.minecraft.backend.host.filters.ParseHostMetrics;
import com.minecraft.backend.host.filters.ReadProc;
import com.minecraft.backend.lifecycle.LifecycleFlow;
import com.minecraft.backend.lifecycle.filters.RunCompose;
import com.minecraft.backend.logs.LogsFlow;
import com.minecraft.backend.metrics.MetricsFlow;
import com.minecraft.backend.metrics.filters.ReadMetrics;
import com.minecraft.backend.players.PlayersFlow;
import com.minecraft.backend.players.filters.ReadOnline;
import com.minecraft.backend.players.filters.ReadPlayerStats;
import com.minecraft.backend.players.filters.ReadPlayers;
import com.minecraft.backend.logs.filters.ReadLogs;
import com.minecraft.backend.properties.PropertiesFlow;
import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.LoadProperties;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.SameOriginFilter;
import com.minecraft.backend.shared.ServerLocks;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.status.StatusFlow;
import com.minecraft.backend.status.filters.ReadStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Every flow over HTTP, with Docker replaced by fakes. */
class FlowsTest {

    @TempDir
    Path root;

    private final List<String> typed = new ArrayList<>();
    private Fixtures.FakeRunner runner;
    private Path plugins;
    private Runnable duringRestart = () -> { };
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        plugins = fx.server.dataDir().resolve("plugins");
        runner = new Fixtures.FakeRunner(command -> {
            if (command.contains("restart")) {
                duringRestart.run();
            }
            return command.contains("ps")
                    ? new CommandResult(0, "{\"State\":\"running\",\"Status\":\"Up 1 minute\"}", "")
                    : new CommandResult(0, "log line\n", "");
        });
        var locks = new ServerLocks();
        var resolve = new ResolveServer(fx.settings);
        var readConfig = fx.readConfig();
        var compose = new Compose(readConfig, runner);
        var readStatus = new ReadStatus(compose, Fixtures.JSON);
        var save = new SaveProperties(readConfig);

        mvc = MockMvcBuilders.standaloneSetup(
                        new StatusFlow(fx.settings, resolve, readStatus),
                        new LifecycleFlow(resolve, new RunCompose(compose), readStatus, locks),
                        new LogsFlow(resolve, new ReadLogs(compose)),
                        new ConfigFlow(resolve, readConfig, new MergeConfig(readConfig), new WriteConfig(Fixtures.JSON)),
                        new PropertiesFlow(resolve, new ReadProperties(), new LoadProperties(),
                                new ApplyPropertyChanges(), save),
                        new DifficultyFlow(new ValidateDifficulty(), resolve, new LoadProperties(),
                                new ApplyPropertyChanges(), save,
                                new SendDifficulty(fx.settings, readStatus, (container, lines) -> typed.addAll(lines))),
                        new AddonsFlow(resolve, new ListAddons(fx.settings), new WriteAddon(fx.settings, readConfig),
                                new DeleteAddon(fx.settings)),
                        new FoldersFlow(resolve, new ListFolders(fx.settings),
                                new WriteFolder(fx.settings, readStatus, readConfig), locks),
                        new MetricsFlow(resolve, new ReadMetrics(readStatus,
                                path -> com.minecraft.backend.metrics.MetricsFiltersTest.STATS, Fixtures.JSON)),
                        new PlayersFlow(resolve, new ReadPlayers(Fixtures.JSON),
                                new ReadOnline(readStatus, (host, port, password, command) ->
                                        "There are 1 of a max of 20 players online: Steve"),
                                new ReadPlayerStats(Fixtures.JSON)),
                        new HostFlow(HostFiltersTest.fakeProc(Files.createDirectories(root.resolve("proc"))),
                                new ReadProc(Duration.ZERO), new ParseHostMetrics()),
                        new BackupsFlow(resolve, new ListBackups(root.resolve("backup")),
                                new CreateBackup(root.resolve("backup"), readStatus, (host, port, password, command) -> ""),
                                new FindBackup(root.resolve("backup")), new RestoreBackup(readStatus, readConfig), locks))
                .setControllerAdvice(new ApiException.Handler())
                .addFilters(new SameOriginFilter())
                .build();
    }

    @Test
    void listsServersWithTheirState() throws Exception {
        mvc.perform(get("/api/servers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("paper"))
                .andExpect(jsonPath("$[0].state").value("running"));
    }

    @Test
    void runsLifecycleActionsThroughCompose() throws Exception {
        mvc.perform(post("/api/servers/paper/restart")).andExpect(status().isOk());

        assertThat(runner.commands.getFirst()).endsWith("restart", "paper");
    }

    @Test
    void returnsTheLogs() throws Exception {
        mvc.perform(get("/api/servers/paper/logs").param("tail", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("log line"));
    }

    @Test
    void patchesTheConfig() throws Exception {
        mvc.perform(patch("/api/servers/paper/config").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"build\":{\"PAPER_VERSION\":\"26.4\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.PAPER_VERSION").value("26.4"))
                .andExpect(jsonPath("$.env.HOST_PORT").value("25565"));
    }

    @Test
    void savesTheDifficultyAndTypesItInTheRunningServer() throws Exception {
        mvc.perform(put("/api/servers/paper/difficulty").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"hard\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedNow").value(true));

        mvc.perform(get("/api/servers/paper/properties/world"))
                .andExpect(jsonPath("$.difficulty").value("hard"));
        assertThat(typed).containsExactly(
                "execute in minecraft:overworld run difficulty hard",
                "execute in minecraft:the_end run difficulty hard");
    }

    @Test
    void answersUnknownServersWithNotFound() throws Exception {
        mvc.perform(get("/api/servers/forge"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void answersInvalidInputWithBadRequest() throws Exception {
        mvc.perform(put("/api/servers/paper/difficulty").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"insane\"}"))
                .andExpect(status().isBadRequest());
    }

    private static MockMultipartFile jar(String name) {
        return new MockMultipartFile("file", name, "application/java-archive", new byte[] {1, 2, 3});
    }

    @Test
    void addsReplacesAndDeletesPlugins() throws Exception {
        mvc.perform(multipart("/api/servers/paper/addons").file(jar("worldedit-7.jar")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("worldedit-7.jar"))
                .andExpect(jsonPath("$.size").value(3));

        mvc.perform(multipart(HttpMethod.PUT, "/api/servers/paper/addons/worldedit-7.jar").file(jar("worldedit-8.jar")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("worldedit-8.jar"));

        mvc.perform(get("/api/servers/paper/addons"))
                .andExpect(jsonPath("$.folder").value("plugins"))
                .andExpect(jsonPath("$.files.length()").value(1))
                .andExpect(jsonPath("$.files[0].name").value("worldedit-8.jar"));

        mvc.perform(delete("/api/servers/paper/addons/worldedit-8.jar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.files.length()").value(0));
    }

    @Test
    void listsTheFoldersAndRefusesThemWhileTheServerRuns() throws Exception {
        mvc.perform(get("/api/servers/paper/folders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("plugins"))
                .andExpect(jsonPath("$[1].name").value("config"))
                .andExpect(jsonPath("$[1].files").value(0));

        mvc.perform(multipart("/api/servers/paper/folders/config")
                        .file(new MockMultipartFile("file", "paper-global.yml", "text/yaml", "a: 1".getBytes()))
                        .param("path", "paper-global.yml"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Stop paper")));
    }

    @Test
    void refusesFilesWithoutTheirPaths() throws Exception {
        mvc.perform(multipart("/api/servers/paper/folders/config")
                        .file(new MockMultipartFile("file", "a.yml", "text/yaml", "a".getBytes()))
                        .file(new MockMultipartFile("file", "b.yml", "text/yaml", "b".getBytes()))
                        .param("path", "a.yml"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void answersAnExistingNameWithConflict() throws Exception {
        mvc.perform(multipart("/api/servers/paper/addons").file(jar("a.jar"))).andExpect(status().isCreated());

        mvc.perform(multipart("/api/servers/paper/addons").file(jar("a.jar")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void readsTheMetrics() throws Exception {
        mvc.perform(get("/api/servers/paper/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.cpu.cores").value(20))
                .andExpect(jsonPath("$.threads").value(87));
    }

    @Test
    void readsThePlayers() throws Exception {
        mvc.perform(get("/api/servers/paper/players"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/servers/paper/players/online"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/servers/paper/players/11111111-1111-1111-1111-111111111111/stats"))
                .andExpect(status().isNotFound());
    }

    @Test
    void readsTheMachineMetrics() throws Exception {
        mvc.perform(get("/api/host/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpu.cores").value(2))
                .andExpect(jsonPath("$.threads").value(812))
                .andExpect(jsonPath("$.network.received").value(1100));
    }

    @Test
    void listsAndGuardsTheBackups() throws Exception {
        mvc.perform(get("/api/servers/paper/backups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/servers/paper/backups/notes.txt"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/servers/paper/backups/world-2026-01-01_00-00-00.zip/restore"))
                .andExpect(status().isNotFound());
    }

    @Test
    void refusesChangesSentFromAnotherSite() throws Exception {
        mvc.perform(multipart("/api/servers/paper/addons")
                        .file(new MockMultipartFile("file", "evil.jar", "application/java-archive", new byte[] {1}))
                        .header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Changes are only accepted from the panel's own page"));

        assertThat(plugins.resolve("evil.jar")).doesNotExist();
        mvc.perform(get("/api/servers").header("Origin", "https://evil.example")).andExpect(status().isOk());
    }

    @Test
    void refusesABackupWhileAnActionRunsOnTheServer() throws Exception {
        List<Integer> during = new ArrayList<>();
        duringRestart = () -> {
            try {
                during.add(mvc.perform(post("/api/servers/paper/backups")).andReturn().getResponse().getStatus());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };

        mvc.perform(post("/api/servers/paper/restart")).andExpect(status().isOk());

        assertThat(during).containsExactly(409);
        // Free again once the action ends
        duringRestart = () -> { };
        mvc.perform(post("/api/servers/paper/restart")).andExpect(status().isOk());
    }
}
