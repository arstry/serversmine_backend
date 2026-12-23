package com.minecraft.backend.properties.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Edited lines → saved in the data volume; passes on the resulting keys. */
@Component
public class SaveProperties implements Filter<Job<PropertiesChange>, Map<String, String>> {

    private final ReadConfig readConfig;

    public SaveProperties(ReadConfig readConfig) {
        this.readConfig = readConfig;
    }

    @Override
    public Map<String, String> apply(Job<PropertiesChange> job) {
        var owner = readConfig.apply(job.server());
        // In place of whatever has the name, a link the server made included
        try (var root = VolumeFiles.root(job.server().dataDir())) {
            root.write(job.payload().file().fileName(), String.join("\n", job.payload().lines()) + "\n", owner);
        }
        return ReadProperties.parse(job.payload().lines());
    }
}
