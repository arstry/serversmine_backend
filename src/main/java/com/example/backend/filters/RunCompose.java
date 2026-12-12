package com.example.backend.filters;

import com.example.backend.messages.Action;
import com.example.backend.messages.Job;
import com.example.backend.messages.Server;
import com.example.backend.pipeline.Filter;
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
