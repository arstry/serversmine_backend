package com.minecraft.backend.filters;

import com.minecraft.backend.messages.Job;
import com.minecraft.backend.messages.PropertiesFile;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.support.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Properties file → its keys and values; empty when the file does not exist yet. */
@Component
public class ReadProperties implements Filter<Job<PropertiesFile>, Map<String, String>> {

    @Override
    public Map<String, String> apply(Job<PropertiesFile> job) {
        return PropertiesLines.parse(lines(job.server().dataDir().resolve(job.payload().fileName())));
    }

    static List<String> lines(Path file) {
        try {
            return Files.exists(file) ? Files.readAllLines(file) : List.of();
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
    }
}
