package com.minecraft.backend.players.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Job;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Player UUID → all the statistics the server keeps for them, by category
 * (minecraft:custom, minecraft:mined...) and then by key. Play time and other
 * times stay in ticks, as the game writes them.
 */
@Component
public class ReadPlayerStats implements Filter<Job<String>, Map<String, Map<String, Long>>> {

    private final JsonMapper json;

    public ReadPlayerStats(JsonMapper json) {
        this.json = json;
    }

    @Override
    public Map<String, Map<String, Long>> apply(Job<String> job) {
        if (!PlayerFiles.isUuid(job.payload())) {
            throw ApiException.badRequest("Invalid player UUID: " + job.payload());
        }
        JsonNode file = PlayerFiles.read(json, job.server(), PlayerFiles.statsDir(job.server()).resolve(job.payload() + ".json"));
        if (file == null) {
            throw ApiException.notFound("No statistics for player " + job.payload());
        }
        Map<String, Map<String, Long>> categories = new TreeMap<>();
        file.path("stats").propertyStream().forEach(category -> {
            Map<String, Long> counts = new LinkedHashMap<>();
            category.getValue().propertyStream()
                    .sorted(Map.Entry.<String, JsonNode>comparingByValue(
                            (a, b) -> Long.compare(b.asLong(), a.asLong())))
                    .forEach(count -> counts.put(count.getKey(), count.getValue().asLong()));
            categories.put(category.getKey(), counts);
        });
        return categories;
    }
}
