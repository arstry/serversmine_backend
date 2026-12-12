package com.minecraft.backend.host.filters;

import com.minecraft.backend.host.messages.ProcFiles;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The machine's /proc folder → the files the metrics need. /proc/stat is read
 * twice, {@code minecraft.host-sample} apart, since CPU use is a difference.
 */
@Component
public class ReadProc implements Filter<Path, ProcFiles> {

    private final Duration sample;

    public ReadProc(@Value("${minecraft.host-sample}") Duration sample) {
        this.sample = sample;
    }

    @Override
    public ProcFiles apply(Path proc) {
        String before = read(proc.resolve("stat"));
        try {
            Thread.sleep(sample);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.failed("Interrupted while sampling the CPU");
        }
        return new ProcFiles(before, read(proc.resolve("stat")), read(proc.resolve("meminfo")),
                read(proc.resolve("loadavg")), read(proc.resolve("1/net/dev")), read(proc.resolve("diskstats")));
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw ApiException.failed("Cannot read the machine's " + file + ": is /proc mounted there?");
        }
    }
}
