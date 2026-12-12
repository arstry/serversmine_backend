package com.minecraft.backend.messages;

import java.util.List;
import java.util.Map;

/** A properties file being edited: its lines as on disk and the keys to set. */
public record PropertiesEdit(PropertiesFile file, List<String> lines, Map<String, String> values) {
}
