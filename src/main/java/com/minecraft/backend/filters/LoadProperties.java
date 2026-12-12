package com.minecraft.backend.filters;

import com.minecraft.backend.messages.Job;
import com.minecraft.backend.messages.PropertiesChange;
import com.minecraft.backend.messages.PropertiesEdit;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.support.ApiException;
import org.springframework.stereotype.Component;

/** Change → the file's current lines next to the checked keys to set. */
@Component
public class LoadProperties implements Filter<Job<PropertiesChange>, Job<PropertiesEdit>> {

    @Override
    public Job<PropertiesEdit> apply(Job<PropertiesChange> job) {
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
        return job.with(new PropertiesEdit(change.file(), lines, change.values()));
    }
}
