package com.minecraft.backend.players.filters;

import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Where the players filters find what the server writes about players: the
 * JSON lists at the top of the data volume, and per player files in the world
 * (world/players/... since 26.1, world/stats and world/playerdata before).
 */
final class PlayerFiles {

    private PlayerFiles() {
    }

    static Map<String, String> serverProperties(Server server) {
        return ReadProperties.parse(ReadProperties.lines(server.inData("server.properties")));
    }

    static Path world(Server server) {
        String level = serverProperties(server).getOrDefault("level-name", "world");
        return server.inData(level.isBlank() ? "world" : level);
    }

    static Path statsDir(Server server) {
        return server.inData(firstDir(world(server).resolve("players/stats"), world(server).resolve("stats")));
    }

    static Path dataDir(Server server) {
        return server.inData(firstDir(world(server).resolve("players/data"), world(server).resolve("playerdata")));
    }

    private static Path firstDir(Path current, Path legacy) {
        return Files.isDirectory(current) || !Files.isDirectory(legacy) ? current : legacy;
    }

    /** One of the server's JSON lists (usercache.json, ops.json...); empty when missing. */
    static List<JsonNode> list(JsonMapper json, Server server, String name) {
        JsonNode node = read(json, server, server.dataDir().resolve(name));
        return node == null || !node.isArray() ? List.of() : node.valueStream().toList();
    }

    /** A JSON file of the data volume, or null when it does not exist. */
    static JsonNode read(JsonMapper json, Server server, Path path) {
        Path file = server.inData(path);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            String text = Files.readString(file);
            return text.isBlank() ? null : json.readTree(text);
        } catch (IOException | RuntimeException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
    }

    static boolean isUuid(String value) {
        return value != null && value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    }
}
