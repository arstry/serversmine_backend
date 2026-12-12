package com.minecraft.backend.filters;

import com.minecraft.backend.messages.Job;
import com.minecraft.backend.messages.PropertiesEdit;
import com.minecraft.backend.pipeline.Filter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Sets the keys in place, keeping comments and order; new keys go at the end. */
@Component
public class ApplyPropertyChanges implements Filter<Job<PropertiesEdit>, Job<PropertiesEdit>> {

    @Override
    public Job<PropertiesEdit> apply(Job<PropertiesEdit> job) {
        PropertiesEdit edit = job.payload();
        Map<String, String> pending = new LinkedHashMap<>(edit.values());
        List<String> lines = new ArrayList<>(edit.lines().size() + pending.size());
        for (String line : edit.lines()) {
            if (PropertiesLines.isEntry(line) && edit.values().containsKey(PropertiesLines.key(line))) {
                String key = PropertiesLines.key(line);
                lines.add(key + "=" + edit.values().get(key));
                pending.remove(key);
            } else {
                lines.add(line);
            }
        }
        pending.forEach((key, value) -> lines.add(key + "=" + value));
        return job.with(new PropertiesEdit(edit.file(), lines, edit.values()));
    }
}
