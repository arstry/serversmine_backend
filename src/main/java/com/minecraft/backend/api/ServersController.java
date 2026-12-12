package com.minecraft.backend.api;

import com.minecraft.backend.messages.Action;
import com.minecraft.backend.messages.DifficultyResult;
import com.minecraft.backend.messages.PropertiesChange;
import com.minecraft.backend.messages.PropertiesFile;
import com.minecraft.backend.messages.Request;
import com.minecraft.backend.messages.ServerConfig;
import com.minecraft.backend.messages.ServerStatus;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.settings.MinecraftSettings;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** HTTP in, pipeline run, HTTP out: no logic of its own. */
@RestController
@RequestMapping("/api/servers")
public class ServersController {

    private final MinecraftSettings settings;
    private final Pipeline<String, ServerStatus> status;
    private final Pipeline<Request<Action>, ServerStatus> lifecycle;
    private final Pipeline<Request<Integer>, List<String>> logs;
    private final Pipeline<String, ServerConfig> readConfig;
    private final Pipeline<Request<ServerConfig>, ServerConfig> updateConfig;
    private final Pipeline<Request<PropertiesFile>, Map<String, String>> readProperties;
    private final Pipeline<Request<PropertiesChange>, Map<String, String>> updateProperties;
    private final Pipeline<Request<String>, DifficultyResult> difficulty;

    public ServersController(
            MinecraftSettings settings,
            Pipeline<String, ServerStatus> status,
            Pipeline<Request<Action>, ServerStatus> lifecycle,
            Pipeline<Request<Integer>, List<String>> logs,
            Pipeline<String, ServerConfig> readConfig,
            Pipeline<Request<ServerConfig>, ServerConfig> updateConfig,
            Pipeline<Request<PropertiesFile>, Map<String, String>> readProperties,
            Pipeline<Request<PropertiesChange>, Map<String, String>> updateProperties,
            Pipeline<Request<String>, DifficultyResult> difficulty) {
        this.settings = settings;
        this.status = status;
        this.lifecycle = lifecycle;
        this.logs = logs;
        this.readConfig = readConfig;
        this.updateConfig = updateConfig;
        this.readProperties = readProperties;
        this.updateProperties = updateProperties;
        this.difficulty = difficulty;
    }

    @GetMapping
    public List<ServerStatus> list() {
        return settings.servers().keySet().stream().map(status::run).toList();
    }

    @GetMapping("/{name}")
    public ServerStatus status(@PathVariable String name) {
        return status.run(name);
    }

    /** start, stop, restart or rebuild (build the image from "build", then recreate). */
    @PostMapping("/{name}/{action}")
    public ServerStatus lifecycle(@PathVariable String name, @PathVariable String action) {
        return lifecycle.run(new Request<>(name, Action.from(action)));
    }

    @GetMapping("/{name}/logs")
    public List<String> logs(@PathVariable String name, @RequestParam(defaultValue = "200") int tail) {
        return logs.run(new Request<>(name, tail));
    }

    @GetMapping("/{name}/config")
    public ServerConfig config(@PathVariable String name) {
        return readConfig.run(name);
    }

    /** Only the keys sent change; "build" applies on the next rebuild, "env" on the next start. */
    @PatchMapping("/{name}/config")
    public ServerConfig updateConfig(@PathVariable String name, @RequestBody ServerConfig changes) {
        return updateConfig.run(new Request<>(name, changes));
    }

    @GetMapping("/{name}/properties/{file}")
    public Map<String, String> properties(@PathVariable String name, @PathVariable String file) {
        return readProperties.run(new Request<>(name, PropertiesFile.from(file)));
    }

    /** Applies on the next start, when the server merges its properties again. */
    @PatchMapping("/{name}/properties/{file}")
    public Map<String, String> updateProperties(
            @PathVariable String name, @PathVariable String file, @RequestBody Map<String, String> values) {
        return updateProperties.run(new Request<>(name, new PropertiesChange(PropertiesFile.from(file), values)));
    }

    @PutMapping("/{name}/difficulty")
    public DifficultyResult difficulty(@PathVariable String name, @RequestBody DifficultyChange change) {
        return difficulty.run(new Request<>(name, change.difficulty()));
    }

    public record DifficultyChange(String difficulty) {
    }
}
