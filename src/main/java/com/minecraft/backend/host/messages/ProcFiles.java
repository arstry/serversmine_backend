package com.minecraft.backend.host.messages;

/**
 * The machine's /proc files the metrics come from, as read.
 *
 * @param statBefore /proc/stat, then {@code statAfter} a moment later: CPU use is their difference
 * @param netDev     /proc/1/net/dev: the host's own network namespace, not the backend's
 */
public record ProcFiles(String statBefore, String statAfter, String meminfo, String loadavg, String netDev,
        String diskstats) {
}
