package com.minecraft.backend.properties.messages;

import java.util.List;
import java.util.Map;

/**
 * Keys to set in one properties file and, once loaded, the file's lines.
 *
 * @param lines empty until the file is read
 */
public record PropertiesChange(PropertiesFile file, Map<String, String> values, List<String> lines) {

    public PropertiesChange(PropertiesFile file, Map<String, String> values) {
        this(file, values, List.of());
    }

    public PropertiesChange withLines(List<String> next) {
        return new PropertiesChange(file, values, next);
    }
}
