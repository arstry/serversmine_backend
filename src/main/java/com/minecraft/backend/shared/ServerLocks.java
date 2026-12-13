package com.minecraft.backend.shared;

import com.minecraft.backend.pipeline.Filter;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * One long action at a time per server: lifecycle, backups and restores read
 * the container's state and then act on it, and two at once could restore a
 * world while it starts, or copy it while it is replaced. A second action
 * does not wait: it is refused, and the panel says why.
 *
 * <p>The only state the pipelines share, so the filters themselves stay stateless.
 */
@Component
public class ServerLocks {

    private final Set<String> busy = ConcurrentHashMap.newKeySet();

    /** The filter, run only while no other exclusive filter runs for the same server. */
    public <I, O> Filter<I, O> exclusive(Function<? super I, String> server, Filter<I, O> work) {
        return input -> {
            String name = server.apply(input);
            if (!busy.add(name)) {
                throw ApiException.conflict(name + " is busy with another action: try again when it ends");
            }
            try {
                return work.apply(input);
            } finally {
                busy.remove(name);
            }
        };
    }
}
