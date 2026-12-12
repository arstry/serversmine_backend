package com.example.backend.messages;

import java.util.Map;

/** Keys to set in one properties file. */
public record PropertiesChange(PropertiesFile file, Map<String, String> values) {
}
