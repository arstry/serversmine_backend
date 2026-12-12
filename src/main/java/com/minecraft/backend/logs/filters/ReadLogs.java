package com.minecraft.backend.logs.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import java.util.List;
import org.springframework.stereotype.Component;

/** Number of lines → the last lines of the server's log. */
@Component
public class ReadLogs implements Filter<Job<Integer>, List<String>> {

    static final int MAX_LINES = 5_000;

    private final Compose compose;

    public ReadLogs(Compose compose) {
        this.compose = compose;
    }

    @Override
    public List<String> apply(Job<Integer> job) {
        int tail = job.payload();
        if (tail < 1 || tail > MAX_LINES) {
            throw ApiException.badRequest("tail must be between 1 and " + MAX_LINES);
        }
        String output = compose.run(job.server(), List.of(
                "logs", "--no-color", "--no-log-prefix", "--tail", Integer.toString(tail), job.server().name())).stdout();
        return output.isEmpty() ? List.of() : output.lines().toList();
    }
}
