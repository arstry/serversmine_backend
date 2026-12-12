package com.example.backend.filters;

import com.example.backend.messages.Job;
import com.example.backend.messages.PropertiesEdit;
import com.example.backend.pipeline.Filter;
import com.example.backend.support.DataFiles;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Edited lines → saved in the data volume; passes on the resulting keys. */
@Component
public class SaveProperties implements Filter<Job<PropertiesEdit>, Map<String, String>> {

    private final ReadConfig readConfig;

    public SaveProperties(ReadConfig readConfig) {
        this.readConfig = readConfig;
    }

    @Override
    public Map<String, String> apply(Job<PropertiesEdit> job) {
        Path file = job.server().dataDir().resolve(job.payload().file().fileName());
        DataFiles.write(file, String.join("\n", job.payload().lines()) + "\n");
        DataFiles.adopt(file, readConfig.apply(job.server()));
        return PropertiesLines.parse(job.payload().lines());
    }
}
