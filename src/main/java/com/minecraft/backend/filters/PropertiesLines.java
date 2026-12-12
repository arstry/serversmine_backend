package com.minecraft.backend.filters;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The key=value reading the servers' build-properties.lua uses. */
final class PropertiesLines {

    private PropertiesLines() {
    }

    static boolean isEntry(String line) {
        String trimmed = line.stripLeading();
        return !trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("!") && line.contains("=");
    }

    static String key(String line) {
        return line.substring(0, line.indexOf('='));
    }

    static Map<String, String> parse(List<String> lines) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : lines) {
            if (isEntry(line)) {
                values.put(key(line), line.substring(line.indexOf('=') + 1));
            }
        }
        return values;
    }
}
