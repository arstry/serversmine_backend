package com.minecraft.backend.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.minecraft.backend.metrics.filters.ReadMetrics;
import com.minecraft.backend.metrics.messages.ServerMetrics;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.status.filters.ReadStatus;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class MetricsFiltersTest {

    /** Trimmed from a real `GET /containers/{name}/stats?stream=false` on cgroup v2. */
    public static final String STATS = """
            {
              "cpu_stats": { "cpu_usage": { "total_usage": 3000000000 }, "system_cpu_usage": 120000000000, "online_cpus": 20 },
              "precpu_stats": { "cpu_usage": { "total_usage": 2000000000 }, "system_cpu_usage": 100000000000 },
              "memory_stats": { "usage": 3221225472, "limit": 16426938368,
                                "stats": { "anon": 2147483648, "file": 1073741824, "inactive_file": 536870912 } },
              "pids_stats": { "current": 87, "limit": 18740 },
              "networks": { "eth0": { "rx_bytes": 1000, "tx_bytes": 2000 }, "eth1": { "rx_bytes": 5, "tx_bytes": 7 } },
              "blkio_stats": { "io_service_bytes_recursive": [
                { "major": 259, "minor": 0, "op": "read", "value": 4096 },
                { "major": 259, "minor": 0, "op": "write", "value": 8192 } ] }
            }
            """;

    @TempDir
    Path root;

    private ReadMetrics metrics(String state, String stats, List<String> asked) throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "{\"State\":\"" + state + "\"}", ""));
        var readStatus = new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON);
        return new ReadMetrics(readStatus, path -> {
            asked.add(path);
            return stats;
        }, Fixtures.JSON);
    }

    @Test
    void readsTheContainerUsageWhileRunning() throws Exception {
        List<String> asked = new ArrayList<>();
        ServerMetrics result = metrics("running", STATS, asked).apply(new Fixtures(root).server);

        assertThat(asked).containsExactly("/containers/paper/stats?stream=false");
        assertThat(result.running()).isTrue();
        assertThat(result.cpu().percent()).isEqualTo(5.0);
        assertThat(result.cpu().cores()).isEqualTo(20);
        assertThat(result.memory().used()).isEqualTo(3221225472L - 536870912L);
        assertThat(result.memory().limit()).isEqualTo(16426938368L);
        assertThat(result.memory().anon()).isEqualTo(2147483648L);
        assertThat(result.memory().file()).isEqualTo(1073741824L);
        assertThat(result.threads()).isEqualTo(87);
        assertThat(result.network().received()).isEqualTo(1005);
        assertThat(result.network().sent()).isEqualTo(2007);
        assertThat(result.disk().read()).isEqualTo(4096);
        assertThat(result.disk().written()).isEqualTo(8192);
    }

    @Test
    void hasNoNumbersWhenStopped() throws Exception {
        List<String> asked = new ArrayList<>();
        ServerMetrics result = metrics("exited", STATS, asked).apply(new Fixtures(root).server);

        assertThat(result).isEqualTo(ServerMetrics.STOPPED);
        assertThat(asked).isEmpty();
    }
}
