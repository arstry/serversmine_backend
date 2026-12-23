package com.minecraft.backend.players.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.players.messages.Player;
import com.minecraft.backend.players.messages.Player.Ban;
import com.minecraft.backend.players.messages.Player.Highlights;
import com.minecraft.backend.shared.messages.Server;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Server → everyone it knows, from its files: who joined (usercache.json and
 * the per player files in the world), ops, whitelist and bans. Works with the
 * server stopped; the server saves these files while running, so they may be
 * a few minutes behind the game.
 */
@Component
public class ReadPlayers implements Filter<Server, List<Player>> {

    private final JsonMapper json;

    public ReadPlayers(JsonMapper json) {
        this.json = json;
    }

    @Override
    public List<Player> apply(Server server) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Integer> ops = new LinkedHashMap<>();
        Map<String, Ban> bans = new LinkedHashMap<>();
        List<String> whitelisted = new ArrayList<>();

        for (JsonNode entry : PlayerFiles.list(json, server, "usercache.json")) {
            remember(names, entry);
        }
        for (JsonNode entry : PlayerFiles.list(json, server, "ops.json")) {
            ops.put(remember(names, entry), entry.path("level").asInt());
        }
        for (JsonNode entry : PlayerFiles.list(json, server, "whitelist.json")) {
            whitelisted.add(remember(names, entry));
        }
        for (JsonNode entry : PlayerFiles.list(json, server, "banned-players.json")) {
            bans.put(remember(names, entry), new Ban(text(entry, "reason"), text(entry, "source"),
                    text(entry, "created"), text(entry, "expires")));
        }
        String statsDir = PlayerFiles.statsDir(server);
        String dataDir = PlayerFiles.dataDir(server);
        for (String dir : List.of(statsDir, dataDir)) {
            for (String uuid : uuidsIn(server, dir)) {
                names.putIfAbsent(uuid, null);
            }
        }
        names.remove(null);

        return names.entrySet().stream()
                .map(entry -> new Player(entry.getKey(), entry.getValue(),
                        PlayerFiles.modified(server, dataDir, entry.getKey() + ".dat"),
                        highlights(PlayerFiles.read(json, server, statsDir, entry.getKey() + ".json")),
                        ops.get(entry.getKey()), whitelisted.contains(entry.getKey()), bans.get(entry.getKey())))
                .sorted(Comparator.comparing(player -> player.name() == null ? "" : player.name().toLowerCase()))
                .toList();
    }

    private static String remember(Map<String, String> names, JsonNode entry) {
        String uuid = entry.path("uuid").asString(null);
        if (uuid != null) {
            String name = entry.path("name").asString(null);
            if (name != null || !names.containsKey(uuid)) {
                names.put(uuid, name);
            }
        }
        return uuid;
    }

    private static String text(JsonNode entry, String field) {
        return entry.path(field).asString(null);
    }

    private static List<String> uuidsIn(Server server, String dir) {
        return PlayerFiles.names(server, dir).stream()
                .map(name -> name.replaceFirst("\\.(json|dat)$", ""))
                .filter(PlayerFiles::isUuid)
                .toList();
    }

    static Highlights highlights(JsonNode file) {
        if (file == null) {
            return null;
        }
        JsonNode stats = file.path("stats");
        JsonNode custom = stats.path("minecraft:custom");
        long distance = custom.propertyStream()
                .filter(entry -> entry.getKey().endsWith("_one_cm"))
                .mapToLong(entry -> entry.getValue().asLong())
                .sum();
        return new Highlights(
                custom.path("minecraft:play_time").asLong() / 20,
                custom.path("minecraft:deaths").asLong(),
                custom.path("minecraft:mob_kills").asLong(),
                custom.path("minecraft:player_kills").asLong(),
                distance,
                sum(stats.path("minecraft:mined")),
                sum(stats.path("minecraft:crafted")));
    }

    private static long sum(JsonNode counts) {
        return counts.valueStream().mapToLong(JsonNode::asLong).sum();
    }
}
