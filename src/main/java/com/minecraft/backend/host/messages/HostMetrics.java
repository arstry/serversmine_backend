package com.minecraft.backend.host.messages;

/**
 * The whole machine's resource usage, whether the servers run or not.
 *
 * @param threads processes and threads of the machine, counted together
 */
public record HostMetrics(Cpu cpu, Memory memory, long threads, Network network, Disk disk) {

    /**
     * @param percent share of all cores, over the sampling interval
     * @param cores   cores the machine has online
     */
    public record Cpu(double percent, int cores) {
    }

    /**
     * Bytes.
     *
     * @param used  total minus what the kernel says is available
     * @param limit the machine's memory
     * @param anon  the processes' own memory
     * @param file  file cache and buffers
     */
    public record Memory(long used, long limit, long anon, long file) {
    }

    /** Bytes since the machine booted, over its physical interfaces. */
    public record Network(long received, long sent) {
    }

    /** Bytes since the machine booted, over its whole disks. */
    public record Disk(long read, long written) {
    }
}
