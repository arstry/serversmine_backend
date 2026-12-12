package com.minecraft.backend.host;

import com.minecraft.backend.host.filters.ParseHostMetrics;
import com.minecraft.backend.host.filters.ReadProc;
import com.minecraft.backend.host.messages.HostMetrics;
import com.minecraft.backend.pipeline.Pipeline;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/host/metrics: read the machine's /proc → its resource usage. */
@RestController
@RequestMapping("/api/host")
public class HostFlow {

    private final Path proc;
    private final Pipeline<Path, HostMetrics> pipeline;

    public HostFlow(@Value("${minecraft.host-proc}") Path proc, ReadProc read, ParseHostMetrics parse) {
        this.proc = proc;
        this.pipeline = Pipeline.from(read).then(parse);
    }

    @GetMapping("/metrics")
    public HostMetrics metrics() {
        return pipeline.run(proc);
    }
}
