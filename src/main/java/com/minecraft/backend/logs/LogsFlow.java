package com.minecraft.backend.logs;

import com.minecraft.backend.logs.filters.ReadLogs;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/servers/{name}/logs?tail=N: resolve → docker compose logs. */
@RestController
@RequestMapping("/api/servers")
public class LogsFlow {

    private final Pipeline<Request<Integer>, List<String>> pipeline;

    public LogsFlow(ResolveServer resolve, ReadLogs readLogs) {
        this.pipeline = Pipeline.from(resolve.<Integer>keeping()).then(readLogs);
    }

    @GetMapping("/{name}/logs")
    public List<String> logs(@PathVariable String name, @RequestParam(defaultValue = "200") int tail) {
        return pipeline.run(new Request<>(name, tail));
    }
}
