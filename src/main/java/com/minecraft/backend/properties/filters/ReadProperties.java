package com.minecraft.backend.properties.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.messages.PropertiesFile;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Properties file → its keys and values; empty when the file does not exist yet.
 * Also the key=value reading the other properties filters share, the same one
 * the servers' build-properties.lua uses.
 */
@Component
public class ReadProperties implements Filter<Job<PropertiesFile>, Map<String, String>> {

    @Override
    public Map<String, String> apply(Job<PropertiesFile> job) {
        return parse(lines(job.server(), job.payload().fileName()));
    }

    /**
     * A file at the top of the server's data volume, read without following
     * a link even if the running server makes one meanwhile; none when missing.
     */
    public static List<String> lines(Server server, String fileName) {
        try (var root = VolumeFiles.open(server.dataDir(), "")) {
            return root == null ? List.of() : root.lines(fileName);
        }
    }

    public static List<String> lines(Path file) {
        try {
            return Files.exists(file) ? Files.readAllLines(file) : List.of();
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
    }

    public static boolean isEntry(String line) {
        String trimmed = line.stripLeading();
        return !trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("!") && line.contains("=");
    }

    public static String key(String line) {
        return line.substring(0, line.indexOf('='));
    }

    public static Map<String, String> parse(List<String> lines) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : lines) {
            if (isEntry(line)) {
                values.put(key(line), line.substring(line.indexOf('=') + 1));
            }
        }
        return values;
    }
}
