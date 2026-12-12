package com.minecraft.backend.metrics;

import com.minecraft.backend.metrics.filters.ReadMetrics;
import com.minecraft.backend.metrics.messages.ServerMetrics;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.filters.ResolveServer;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/servers/{name}/metrics: resolve → read the container's resource usage. */
@RestController
@RequestMapping("/api/servers")
public class MetricsFlow {

    private final Pipeline<String, ServerMetrics> pipeline;

    public MetricsFlow(ResolveServer resolve, ReadMetrics readMetrics) {
        this.pipeline = Pipeline.from(resolve).then(readMetrics);
    }

    @GetMapping("/{name}/metrics")
    public ServerMetrics metrics(@PathVariable String name) {
        return pipeline.run(name);
    }
}
