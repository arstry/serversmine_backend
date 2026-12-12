package com.minecraft.backend.status;

import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.status.filters.ReadStatus;
import com.minecraft.backend.status.messages.ServerStatus;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/servers and /api/servers/{name}: resolve → read the container state. */
@RestController
@RequestMapping("/api/servers")
public class StatusFlow {

    private final MinecraftSettings settings;
    private final Pipeline<String, ServerStatus> pipeline;

    public StatusFlow(MinecraftSettings settings, ResolveServer resolve, ReadStatus readStatus) {
        this.settings = settings;
        this.pipeline = Pipeline.from(resolve).then(readStatus);
    }

    @GetMapping
    public List<ServerStatus> list() {
        return settings.servers().keySet().stream().map(pipeline::run).toList();
    }

    @GetMapping("/{name}")
    public ServerStatus status(@PathVariable String name) {
        return pipeline.run(name);
    }
}
