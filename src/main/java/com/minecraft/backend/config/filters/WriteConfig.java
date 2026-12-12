package com.minecraft.backend.config.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.ServerConfig;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Config → saved as the server's config.json; passes it on. */
@Component
public class WriteConfig implements Filter<Job<ServerConfig>, ServerConfig> {

    private final JsonMapper json;

    public WriteConfig(JsonMapper json) {
        this.json = json;
    }

    @Override
    public ServerConfig apply(Job<ServerConfig> job) {
        String content = json.writerWithDefaultPrettyPrinter().writeValueAsString(job.payload()) + "\n";
        DataFiles.write(job.server().configFile(), content);
        return job.payload();
    }
}
