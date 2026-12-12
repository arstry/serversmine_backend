package com.example.backend.filters;

import com.example.backend.messages.Job;
import com.example.backend.messages.ServerConfig;
import com.example.backend.pipeline.Filter;
import com.example.backend.support.DataFiles;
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
