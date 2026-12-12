package com.minecraft.backend.config.filters;

import com.minecraft.backend.config.messages.ServerConfig;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Changes → the whole config with them applied. Only keys config.json already
 * has can change: each one is a build arg or a compose variable.
 */
@Component
public class MergeConfig implements Filter<Job<ServerConfig>, Job<ServerConfig>> {

    private final ReadConfig readConfig;

    public MergeConfig(ReadConfig readConfig) {
        this.readConfig = readConfig;
    }

    @Override
    public Job<ServerConfig> apply(Job<ServerConfig> job) {
        ServerConfig current = readConfig.apply(job.server());
        ServerConfig changes = job.payload();
        return job.with(new ServerConfig(
                merge("build", current.build(), changes.build()),
                merge("env", current.env(), changes.env())));
    }

    private static Map<String, String> merge(String section, Map<String, String> current, Map<String, String> changes) {
        Map<String, String> merged = new LinkedHashMap<>(current);
        changes.forEach((key, value) -> {
            if (!current.containsKey(key)) {
                throw ApiException.badRequest("Unknown key " + key + " in " + section);
            }
            if (value == null || value.contains("\n")) {
                throw ApiException.badRequest(section + "." + key + " must be a single-line text");
            }
            merged.put(key, value);
        });
        return merged;
    }
}
