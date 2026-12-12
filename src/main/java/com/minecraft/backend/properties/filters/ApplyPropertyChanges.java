package com.minecraft.backend.properties.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.shared.messages.Job;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Sets the keys in place, keeping comments and order; new keys go at the end. */
@Component
public class ApplyPropertyChanges implements Filter<Job<PropertiesChange>, Job<PropertiesChange>> {

    @Override
    public Job<PropertiesChange> apply(Job<PropertiesChange> job) {
        PropertiesChange edit = job.payload();
        Map<String, String> pending = new LinkedHashMap<>(edit.values());
        List<String> lines = new ArrayList<>(edit.lines().size() + pending.size());
        for (String line : edit.lines()) {
            if (ReadProperties.isEntry(line) && edit.values().containsKey(ReadProperties.key(line))) {
                String key = ReadProperties.key(line);
                lines.add(key + "=" + edit.values().get(key));
                pending.remove(key);
            } else {
                lines.add(line);
            }
        }
        pending.forEach((key, value) -> lines.add(key + "=" + value));
        return job.with(edit.withLines(lines));
    }
}
