package com.minecraft.backend.lifecycle.messages;

import com.minecraft.backend.shared.ApiException;
import java.util.List;

/** Lifecycle actions and the docker compose arguments that carry them out. */
public enum Action {
    START(List.of("up", "-d")),
    STOP(List.of("stop")),
    RESTART(List.of("restart")),
    /** Builds the image again from the "build" section, then recreates the container. */
    REBUILD(List.of("up", "-d", "--build"));

    private final List<String> composeArgs;

    Action(List<String> composeArgs) {
        this.composeArgs = composeArgs;
    }

    public List<String> composeArgs() {
        return composeArgs;
    }

    public static Action from(String name) {
        for (Action action : values()) {
            if (action.name().equalsIgnoreCase(name)) {
                return action;
            }
        }
        throw ApiException.notFound("No action " + name + ": use start, stop, restart or rebuild");
    }
}
