package com.minecraft.backend.metrics.filters;

import com.minecraft.backend.metrics.messages.ServerMetrics;
import com.minecraft.backend.metrics.messages.ServerMetrics.Cpu;
import com.minecraft.backend.metrics.messages.ServerMetrics.Disk;
import com.minecraft.backend.metrics.messages.ServerMetrics.Memory;
import com.minecraft.backend.metrics.messages.ServerMetrics.Network;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.DockerApi;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Server → its container's resource usage, from Docker's stats: one sample,
 * which Docker takes over about a second, the same numbers `docker stats` shows.
 */
@Component
public class ReadMetrics implements Filter<Server, ServerMetrics> {

    private final ReadStatus readStatus;
    private final DockerApi docker;
    private final JsonMapper json;

    public ReadMetrics(ReadStatus readStatus, DockerApi docker, JsonMapper json) {
        this.readStatus = readStatus;
        this.docker = docker;
        this.json = json;
    }

    @Override
    public ServerMetrics apply(Server server) {
        if (!readStatus.apply(server).running()) {
            return ServerMetrics.STOPPED;
        }
        String body = docker.get("/containers/" + URLEncoder.encode(server.name(), StandardCharsets.UTF_8)
                + "/stats?stream=false");
        if (body == null) {
            return ServerMetrics.STOPPED;
        }
        JsonNode stats = json.readTree(body);
        return new ServerMetrics(true, cpu(stats), memory(stats.path("memory_stats")),
                stats.path("pids_stats").path("current").asLong(), network(stats.path("networks")),
                disk(stats.path("blkio_stats").path("io_service_bytes_recursive")));
    }

    /** The container's CPU time over the machine's, between Docker's two samples. */
    private static Cpu cpu(JsonNode stats) {
        JsonNode now = stats.path("cpu_stats");
        JsonNode before = stats.path("precpu_stats");
        double used = now.path("cpu_usage").path("total_usage").asDouble()
                - before.path("cpu_usage").path("total_usage").asDouble();
        double machine = now.path("system_cpu_usage").asDouble() - before.path("system_cpu_usage").asDouble();
        double percent = used > 0 && machine > 0 ? used / machine * 100 : 0;
        return new Cpu(Math.round(percent * 10) / 10.0, now.path("online_cpus").asInt());
    }

    private static Memory memory(JsonNode memory) {
        JsonNode detail = memory.path("stats");
        long usage = memory.path("usage").asLong();
        long inactive = detail.path("inactive_file").asLong();
        return new Memory(Math.max(0, usage - inactive), memory.path("limit").asLong(),
                detail.path("anon").asLong(), detail.path("file").asLong());
    }

    private static Network network(JsonNode networks) {
        long received = 0;
        long sent = 0;
        for (JsonNode network : networks) {
            received += network.path("rx_bytes").asLong();
            sent += network.path("tx_bytes").asLong();
        }
        return new Network(received, sent);
    }

    private static Disk disk(JsonNode entries) {
        long read = 0;
        long written = 0;
        for (JsonNode entry : entries) {
            String op = entry.path("op").asString("");
            if (op.equalsIgnoreCase("read")) {
                read += entry.path("value").asLong();
            } else if (op.equalsIgnoreCase("write")) {
                written += entry.path("value").asLong();
            }
        }
        return new Disk(read, written);
    }
}
