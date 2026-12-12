package com.minecraft.backend.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minecraft.backend.filters.ApplyPropertyChanges;
import com.minecraft.backend.filters.Compose;
import com.minecraft.backend.filters.LoadProperties;
import com.minecraft.backend.filters.MergeConfig;
import com.minecraft.backend.filters.ReadConfig;
import com.minecraft.backend.filters.ReadLogs;
import com.minecraft.backend.filters.ReadProperties;
import com.minecraft.backend.filters.ReadStatus;
import com.minecraft.backend.filters.ResolveServer;
import com.minecraft.backend.filters.RunCompose;
import com.minecraft.backend.filters.SaveProperties;
import com.minecraft.backend.filters.SeedServer;
import com.minecraft.backend.filters.SendDifficulty;
import com.minecraft.backend.filters.ValidateDifficulty;
import com.minecraft.backend.filters.WriteConfig;
import com.minecraft.backend.pipelines.Pipelines;
import com.minecraft.backend.settings.MinecraftSettings;
import com.minecraft.backend.settings.MinecraftSettings.ServerSettings;
import com.minecraft.backend.support.CommandRunner;
import com.minecraft.backend.support.CommandRunner.CommandResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

/** The whole API over real pipelines, with Docker replaced by fakes. */
class ServersControllerTest {

    @TempDir
    Path root;

    private final List<List<String>> commands = new ArrayList<>();
    private final List<String> typed = new ArrayList<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        var settings = new MinecraftSettings(
                root.resolve("home"), root.resolve("config"), root.resolve("data"),
                root.resolve("docker.sock"), Duration.ofSeconds(5),
                Map.of("paper", new ServerSettings(List.of("difficulty {level}"))));
        Path home = root.resolve("home/paper");
        Files.createDirectories(home.resolve("args"));
        Files.writeString(home.resolve("docker-compose.yml"), "services: {}\n");
        Files.writeString(home.resolve("config.json"),
                "{\"build\":{\"PAPER_VERSION\":\"26.3\"},\"env\":{\"HOST_PORT\":\"25565\"}}");
        Files.writeString(home.resolve("args/world.properties"), "difficulty=easy\n");

        JsonMapper json = JsonMapper.builder().build();
        CommandRunner runner = (command, env) -> {
            commands.add(command);
            return command.contains("ps")
                    ? new CommandResult(0, "{\"State\":\"running\",\"Status\":\"Up 1 minute\"}", "")
                    : new CommandResult(0, "log line\n", "");
        };
        var resolve = new ResolveServer(settings);
        var readConfig = new ReadConfig(json);
        var compose = new Compose(readConfig, runner);
        var readStatus = new ReadStatus(compose, json);
        new SeedServer(readConfig).apply(resolve.apply("paper"));

        var pipelines = new Pipelines() {
        };
        var controller = new ServersController(settings,
                invoke(pipelines, "statusPipeline", resolve, readStatus),
                invoke(pipelines, "lifecyclePipeline", resolve, new RunCompose(compose), readStatus),
                invoke(pipelines, "logsPipeline", resolve, new ReadLogs(compose)),
                invoke(pipelines, "readConfigPipeline", resolve, readConfig),
                invoke(pipelines, "updateConfigPipeline", resolve, new MergeConfig(readConfig), new WriteConfig(json)),
                invoke(pipelines, "readPropertiesPipeline", resolve, new ReadProperties()),
                invoke(pipelines, "updatePropertiesPipeline", resolve, new LoadProperties(), new ApplyPropertyChanges(),
                        new SaveProperties(readConfig)),
                invoke(pipelines, "difficultyPipeline", new ValidateDifficulty(), resolve, new LoadProperties(),
                        new ApplyPropertyChanges(), new SaveProperties(readConfig),
                        new SendDifficulty(settings, readStatus, (container, lines) -> typed.addAll(lines))));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiErrors()).build();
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

        assertThat(commands.getFirst()).endsWith("restart", "paper");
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
        assertThat(typed).containsExactly("difficulty hard");
    }

    @Test
    void answersUnknownServersWithNotFound() throws Exception {
        mvc.perform(get("/api/servers/forge")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void answersInvalidInputWithBadRequest() throws Exception {
        mvc.perform(put("/api/servers/paper/difficulty").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"difficulty\":\"insane\"}"))
                .andExpect(status().isBadRequest());
    }

    /** Calls a package-private @Bean method of Pipelines, as Spring does. */
    @SuppressWarnings("unchecked")
    private static <T> T invoke(Pipelines pipelines, String name, Object... args) throws Exception {
        for (var method : Pipelines.class.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                method.setAccessible(true);
                return (T) method.invoke(pipelines, args);
            }
        }
        throw new IllegalArgumentException(name);
    }
}
