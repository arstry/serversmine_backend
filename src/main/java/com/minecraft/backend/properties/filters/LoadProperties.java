package com.minecraft.backend.properties.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Job;
import org.springframework.stereotype.Component;

/** Change → checked, with the file's current lines. */
@Component
public class LoadProperties implements Filter<Job<PropertiesChange>, Job<PropertiesChange>> {

    @Override
    public Job<PropertiesChange> apply(Job<PropertiesChange> job) {
        PropertiesChange change = job.payload();
        if (change.values() == null || change.values().isEmpty()) {
            throw ApiException.badRequest("No properties to change");
        }
        change.values().forEach((key, value) -> {
            if (key.isBlank() || key.contains("=") || key.contains("\n") || key.startsWith("#") || key.startsWith("!")) {
                throw ApiException.badRequest("Invalid property name: " + key);
            }
            if (value == null || value.contains("\n")) {
                throw ApiException.badRequest(key + " must be a single-line text");
            }
        });
        var lines = ReadProperties.lines(job.server().dataDir().resolve(change.file().fileName()));
        return job.with(change.withLines(lines));
    }
}
