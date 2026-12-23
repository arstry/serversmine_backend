package com.minecraft.backend.lifecycle;

import com.minecraft.backend.lifecycle.filters.RunCompose;
import com.minecraft.backend.lifecycle.messages.Action;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.ServerLocks;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import com.minecraft.backend.status.filters.ReadStatus;
import com.minecraft.backend.status.messages.ServerStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /api/servers/{name}/{start|stop|restart|rebuild}:
 * resolve → docker compose → read the container state, one action per server at a time.
 */
@RestController
@RequestMapping("/api/servers")
public class LifecycleFlow {

    private final Pipeline<Request<Action>, ServerStatus> pipeline;

    public LifecycleFlow(ResolveServer resolve, RunCompose runCompose, ReadStatus readStatus, ServerLocks locks) {
        this.pipeline = Pipeline.from(resolve.<Action>keeping())
                .then(locks.exclusive(job -> job.server().name(), runCompose.then(readStatus)));
    }

    @PostMapping("/{name}/{action}")
    public ServerStatus run(@PathVariable String name, @PathVariable String action) {
        return pipeline.run(new Request<>(name, Action.from(action)));
    }
}
