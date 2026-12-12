package com.minecraft.backend.support;

import java.util.List;

/** Types lines into a running container's console, as `docker attach` would. */
public interface DockerConsole {

    void send(String container, List<String> lines);
}
