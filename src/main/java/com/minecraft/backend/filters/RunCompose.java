package com.minecraft.backend.filters;

import com.minecraft.backend.messages.Action;
import com.minecraft.backend.messages.Job;
import com.minecraft.backend.messages.Server;
import com.minecraft.backend.pipeline.Filter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Lifecycle action → carried out by docker compose; passes the server on. */
@Component
public class RunCompose implements Filter<Job<Action>, Server> {

    private final Compose compose;

    public RunCompose(Compose compose) {
        this.compose = compose;
    }

    @Override
    public Server apply(Job<Action> job) {
        List<String> args = new ArrayList<>(job.payload().composeArgs());
        args.add(job.server().name());
        compose.run(job.server(), args);
        return job.server();
    }
}
