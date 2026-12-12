package com.minecraft.backend.shared.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.shared.messages.ServerConfig;
import java.io.IOException;
import java.nio.file.Files;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Server → its config.json from the config volume. */
@Component
public class ReadConfig implements Filter<Server, ServerConfig> {

    private final JsonMapper json;

    public ReadConfig(JsonMapper json) {
        this.json = json;
    }

    @Override
    public ServerConfig apply(Server server) {
        if (!Files.isRegularFile(server.configFile())) {
            throw ApiException.failed("No config for " + server.name() + " at " + server.configFile());
        }
        try {
            return json.readValue(Files.readString(server.configFile()), ServerConfig.class);
        } catch (IOException | JacksonException e) {
            throw ApiException.failed("Cannot read " + server.configFile() + ": " + e.getMessage());
        }
    }
}
