package com.minecraft.backend.host;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.host.filters.ParseHostMetrics;
import com.minecraft.backend.host.filters.ReadProc;
import com.minecraft.backend.host.messages.HostMetrics;
import com.minecraft.backend.shared.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class HostFiltersTest {

    @TempDir
    Path proc;

    /** Writes a /proc folder whose CPU went 25% busy between the two reads. */
    public static Path fakeProc(Path proc) throws Exception {
        Files.writeString(proc.resolve("stat"), """
                cpu  1000 0 500 8000 500 0 0 0 0 0
                cpu0 500 0 250 4000 250 0 0 0 0 0
                cpu1 500 0 250 4000 250 0 0 0 0 0
                intr 0
                """);
        Files.writeString(proc.resolve("meminfo"), """
                MemTotal:       16000000 kB
                MemFree:         2000000 kB
                MemAvailable:   10000000 kB
                Buffers:          500000 kB
                Cached:          4500000 kB
                AnonPages:       5000000 kB
                """);
        Files.writeString(proc.resolve("loadavg"), "0.50 0.40 0.30 2/812 4242\n");
        Files.createDirectories(proc.resolve("1/net"));
        Files.writeString(proc.resolve("1/net/dev"), """
                Inter-|   Receive                                                |  Transmit
                 face |bytes    packets errs drop fifo frame compressed multicast|bytes    packets errs drop fifo colls carrier compressed
                    lo:  999 1 0 0 0 0 0 0  999 1 0 0 0 0 0 0
                  eth0: 1000 1 0 0 0 0 0 0 2000 1 0 0 0 0 0 0
                 wlan0:  100 1 0 0 0 0 0 0  200 1 0 0 0 0 0 0
               docker0:  555 1 0 0 0 0 0 0  555 1 0 0 0 0 0 0
              veth1234:  555 1 0 0 0 0 0 0  555 1 0 0 0 0 0 0
                """);
        Files.writeString(proc.resolve("diskstats"), """
                 259       0 nvme0n1 100 0 2000 0 50 0 4000 0 0 0 0
                 259       1 nvme0n1p1 100 0 2000 0 50 0 4000 0 0 0 0
                   8       0 sda 10 0 100 0 5 0 200 0 0 0 0
                   8       1 sda1 10 0 100 0 5 0 200 0 0 0 0
                   7       0 loop0 10 0 999 0 5 0 999 0 0 0 0
                 253       0 dm-0 10 0 999 0 5 0 999 0 0 0 0
                """);
        return proc;
    }

    @Test
    void readsTheMachineUsage() throws Exception {
        var read = new ReadProc(Duration.ZERO);
        var files = read.apply(fakeProc(proc));
        // The second sample: 300 more jiffies busy, 900 more idle
        files = new com.minecraft.backend.host.messages.ProcFiles(files.statBefore(),
                "cpu  1200 0 600 8800 600 0 0 0 0 0\ncpu0 0\ncpu1 0\n", files.meminfo(), files.loadavg(),
                files.netDev(), files.diskstats());

        HostMetrics metrics = new ParseHostMetrics().apply(files);

        assertThat(metrics.cpu().percent()).isEqualTo(25.0);
        assertThat(metrics.cpu().cores()).isEqualTo(2);
        assertThat(metrics.memory().used()).isEqualTo(6000000L * 1024);
        assertThat(metrics.memory().limit()).isEqualTo(16000000L * 1024);
        assertThat(metrics.memory().anon()).isEqualTo(5000000L * 1024);
        assertThat(metrics.memory().file()).isEqualTo(5000000L * 1024);
        assertThat(metrics.threads()).isEqualTo(812);
        assertThat(metrics.network().received()).isEqualTo(1100);
        assertThat(metrics.network().sent()).isEqualTo(2200);
        assertThat(metrics.disk().read()).isEqualTo((2000 + 100) * 512L);
        assertThat(metrics.disk().written()).isEqualTo((4000 + 200) * 512L);
    }

    @Test
    void failsWhenProcIsNotMounted() {
        assertThatThrownBy(() -> new ReadProc(Duration.ZERO).apply(proc.resolve("missing")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("is /proc mounted there?");
    }
}
