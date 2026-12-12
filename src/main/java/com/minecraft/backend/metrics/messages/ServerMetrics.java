package com.minecraft.backend.metrics.messages;

/**
 * A server's resource usage, as Docker measures its container. Everything but
 * running is null when the server is not running.
 *
 * @param threads processes and threads of the container, counted together
 */
public record ServerMetrics(boolean running, Cpu cpu, Memory memory, Long threads, Network network, Disk disk) {

    public static final ServerMetrics STOPPED = new ServerMetrics(false, null, null, null, null, null);

    /**
     * @param percent share of the whole machine, over about the last second
     * @param cores   cores the server can use
     */
    public record Cpu(double percent, int cores) {
    }

    /**
     * Bytes.
     *
     * @param used  in use, without the file cache the kernel may drop
     * @param limit the container's limit, or the machine's memory when it has none
     * @param anon  the processes' own memory
     * @param file  file cache
     */
    public record Memory(long used, long limit, long anon, long file) {
    }

    /** Bytes since the container started. */
    public record Network(long received, long sent) {
    }

    /** Bytes since the container started. */
    public record Disk(long read, long written) {
    }
}
