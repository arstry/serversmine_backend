package com.minecraft.backend.properties.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import java.nio.file.Path;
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
        Path file = job.server().dataDir().resolve(job.payload().file().fileName());
        DataFiles.write(file, String.join("\n", job.payload().lines()) + "\n");
        DataFiles.adopt(file, readConfig.apply(job.server()));
        return ReadProperties.parse(job.payload().lines());
    }
}
