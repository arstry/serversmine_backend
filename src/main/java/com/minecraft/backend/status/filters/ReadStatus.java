package com.minecraft.backend.status.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.messages.ServerStatus;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Server → its container's state, from docker compose ps. */
@Component
public class ReadStatus implements Filter<Server, ServerStatus> {

    private final Compose compose;
    private final JsonMapper json;

    public ReadStatus(Compose compose, JsonMapper json) {
        this.compose = compose;
        this.json = json;
    }

    @Override
    public ServerStatus apply(Server server) {
        String output = compose.run(server, List.of("ps", "--all", "--format", "json", server.name())).stdout();
        // One JSON object per line, or an array on older compose versions
        for (String line : output.strip().split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            JsonNode node = json.readTree(line);
            JsonNode container = node.isArray() ? (node.isEmpty() ? null : node.get(0)) : node;
            if (container != null) {
                return new ServerStatus(server.name(), container.path("State").asString(""),
                        container.path("Status").asString(""));
            }
        }
        return new ServerStatus(server.name(), ServerStatus.ABSENT, "");
    }
}
