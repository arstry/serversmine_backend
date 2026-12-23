package com.minecraft.backend.players.filters;

import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.messages.Server;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Where the players filters find what the server writes about players: the
 * JSON lists at the top of the data volume, and per player files in the world
 * (world/players/... since 26.1, world/stats and world/playerdata before).
 * Folders go by their path in the volume and are read without following
 * links, as the server may be running and making them.
 */
final class PlayerFiles {

    private PlayerFiles() {
    }

    static Map<String, String> serverProperties(Server server) {
        return ReadProperties.parse(ReadProperties.lines(server, "server.properties"));
    }

    /** The world folder: level-name, a path inside the volume. */
    static String world(Server server) {
        String level = serverProperties(server).getOrDefault("level-name", "world").trim();
        return level.isEmpty() ? "world" : level;
    }

    static String statsDir(Server server) {
        String world = world(server);
        return firstDir(server, world + "/players/stats", world + "/stats");
    }

    static String dataDir(Server server) {
        String world = world(server);
        return firstDir(server, world + "/players/data", world + "/playerdata");
    }

    private static String firstDir(Server server, String current, String legacy) {
        return isDir(server, current) || !isDir(server, legacy) ? current : legacy;
    }

    private static boolean isDir(Server server, String relative) {
        try (var dir = VolumeFiles.open(server.dataDir(), relative)) {
            return dir != null;
        }
    }

    /** One of the server's JSON lists (usercache.json, ops.json...); empty when missing. */
    static List<JsonNode> list(JsonMapper json, Server server, String name) {
        JsonNode node = read(json, server, "", name);
        return node == null || !node.isArray() ? List.of() : node.valueStream().toList();
    }

    /** A JSON file in a folder of the data volume, or null when either does not exist. */
    static JsonNode read(JsonMapper json, Server server, String dir, String name) {
        try (var folder = VolumeFiles.open(server.dataDir(), dir)) {
            String text = folder == null ? null : folder.readText(name);
            return text == null || text.isBlank() ? null : json.readTree(text);
        } catch (RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw ApiException.failed("Cannot read " + dir + "/" + name + ": " + e.getMessage());
        }
    }

    /** The names in a folder of the data volume; none when it does not exist. */
    static List<String> names(Server server, String dir) {
        try (var folder = VolumeFiles.open(server.dataDir(), dir)) {
            return folder == null ? List.of() : folder.list();
        }
    }

    /** When a regular file in the folder last changed; null when it is missing or not a file. */
    static Instant modified(Server server, String dir, String name) {
        try (var folder = VolumeFiles.open(server.dataDir(), dir)) {
            BasicFileAttributes attributes = folder == null ? null : folder.attributes(name);
            return attributes != null && attributes.isRegularFile() ? attributes.lastModifiedTime().toInstant() : null;
        }
    }

    static boolean isUuid(String value) {
        return value != null && value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    }
}
