package com.minecraft.backend.config;

import com.minecraft.backend.config.filters.MergeConfig;
import com.minecraft.backend.config.filters.WriteConfig;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import com.minecraft.backend.shared.messages.ServerConfig;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/servers/{name}/config: resolve → read config.json.
 * PATCH: resolve → merge the changed keys → write config.json.
 */
@RestController
@RequestMapping("/api/servers")
public class ConfigFlow {

    private final Pipeline<String, ServerConfig> read;
    private final Pipeline<Request<ServerConfig>, ServerConfig> update;

    public ConfigFlow(ResolveServer resolve, ReadConfig readConfig, MergeConfig mergeConfig, WriteConfig writeConfig) {
        this.read = Pipeline.from(resolve).then(readConfig);
        this.update = Pipeline.from(resolve.<ServerConfig>keeping()).then(mergeConfig).then(writeConfig);
    }

    @GetMapping("/{name}/config")
    public ServerConfig read(@PathVariable String name) {
        return read.run(name);
    }

    /** Only the keys sent change; "build" applies on the next rebuild, "env" on the next start. */
    @PatchMapping("/{name}/config")
    public ServerConfig update(@PathVariable String name, @RequestBody ServerConfig changes) {
        return update.run(new Request<>(name, changes));
    }
}
