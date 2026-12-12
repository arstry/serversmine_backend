package com.minecraft.backend.config.messages;

import java.util.LinkedHashMap;
import java.util.Map;

/** A server's config.json: build args of its image and environment of its container. */
public record ServerConfig(Map<String, String> build, Map<String, String> env) {

    public ServerConfig {
        build = build == null ? new LinkedHashMap<>() : new LinkedHashMap<>(build);
        env = env == null ? new LinkedHashMap<>() : new LinkedHashMap<>(env);
    }

    /** Both sections in one map, as compose reads them from the environment. */
    public Map<String, String> all() {
        Map<String, String> all = new LinkedHashMap<>(build);
        all.putAll(env);
        return all;
    }
}
