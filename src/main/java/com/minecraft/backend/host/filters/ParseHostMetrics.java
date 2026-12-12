package com.minecraft.backend.host.filters;

import com.minecraft.backend.host.messages.HostMetrics;
import com.minecraft.backend.host.messages.HostMetrics.Cpu;
import com.minecraft.backend.host.messages.HostMetrics.Disk;
import com.minecraft.backend.host.messages.HostMetrics.Memory;
import com.minecraft.backend.host.messages.HostMetrics.Network;
import com.minecraft.backend.host.messages.ProcFiles;
import com.minecraft.backend.pipeline.Filter;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** The machine's /proc files → its resource usage. */
@Component
public class ParseHostMetrics implements Filter<ProcFiles, HostMetrics> {

    /** Bridges and container ends repeat the traffic of the physical interfaces. */
    private static final Pattern VIRTUAL_NET = Pattern.compile("lo|veth.*|docker.*|br-.*|virbr.*");
    /** Partitions, device-mapper, RAID and memory disks repeat the whole disks' I/O. */
    private static final Pattern NOT_A_DISK = Pattern.compile(
            "(loop|ram|zram|dm-|md|sr).*|(sd|vd|xvd|hd)[a-z]+\\d+|(nvme\\d+n\\d+|mmcblk\\d+)p\\d+");
    /** /proc/diskstats always counts 512-byte sectors. */
    private static final long SECTOR = 512;

    @Override
    public HostMetrics apply(ProcFiles files) {
        return new HostMetrics(cpu(files.statBefore(), files.statAfter()), memory(files.meminfo()),
                threads(files.loadavg()), network(files.netDev()), disk(files.diskstats()));
    }

    /** Busy time over all time between the two samples of the aggregate "cpu" line. */
    private static Cpu cpu(String before, String after) {
        long[] then = cpuTimes(before);
        long[] now = cpuTimes(after);
        long total = now[0] - then[0];
        long idle = now[1] - then[1];
        double percent = total > 0 ? (double) (total - idle) / total * 100 : 0;
        int cores = (int) after.lines().filter(line -> line.matches("cpu\\d+\\s.*")).count();
        return new Cpu(Math.round(percent * 10) / 10.0, cores);
    }

    /** {total, idle} jiffies: user..steal, since guest time is already inside user. */
    private static long[] cpuTimes(String stat) {
        String line = stat.lines().filter(l -> l.startsWith("cpu ")).findFirst().orElse("cpu");
        String[] fields = line.trim().split("\\s+");
        long total = 0;
        for (int i = 1; i < fields.length && i <= 8; i++) {
            total += Long.parseLong(fields[i]);
        }
        long idle = field(fields, 4) + field(fields, 5);
        return new long[] {total, idle};
    }

    private static long field(String[] fields, int index) {
        return index < fields.length ? Long.parseLong(fields[index]) : 0;
    }

    private static Memory memory(String meminfo) {
        Map<String, Long> kb = new HashMap<>();
        meminfo.lines().forEach(line -> {
            String[] parts = line.split(":\\s*");
            if (parts.length == 2) {
                kb.put(parts[0], Long.parseLong(parts[1].replace("kB", "").trim()));
            }
        });
        long total = kb.getOrDefault("MemTotal", 0L);
        long available = kb.getOrDefault("MemAvailable", 0L);
        long file = kb.getOrDefault("Cached", 0L) + kb.getOrDefault("Buffers", 0L);
        return new Memory((total - available) * 1024, total * 1024, kb.getOrDefault("AnonPages", 0L) * 1024,
                file * 1024);
    }

    /** The fourth field of loadavg is "running/total" scheduling entities. */
    private static long threads(String loadavg) {
        String[] fields = loadavg.trim().split("\\s+");
        return fields.length > 3 ? Long.parseLong(fields[3].substring(fields[3].indexOf('/') + 1)) : 0;
    }

    private static Network network(String netDev) {
        long received = 0;
        long sent = 0;
        for (String line : netDev.lines().toList()) {
            int colon = line.indexOf(':');
            if (colon < 0 || VIRTUAL_NET.matcher(line.substring(0, colon).trim()).matches()) {
                continue;
            }
            String[] fields = line.substring(colon + 1).trim().split("\\s+");
            received += Long.parseLong(fields[0]);
            sent += Long.parseLong(fields[8]);
        }
        return new Network(received, sent);
    }

    private static Disk disk(String diskstats) {
        long read = 0;
        long written = 0;
        for (String line : diskstats.lines().toList()) {
            String[] fields = line.trim().split("\\s+");
            if (fields.length < 10 || NOT_A_DISK.matcher(fields[2]).matches()) {
                continue;
            }
            read += Long.parseLong(fields[5]) * SECTOR;
            written += Long.parseLong(fields[9]) * SECTOR;
        }
        return new Disk(read, written);
    }
}
