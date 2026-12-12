package com.minecraft.backend.properties.messages;

import com.minecraft.backend.shared.ApiException;

/** The properties files kept in a server's data volume. */
public enum PropertiesFile {
    SERVER("server.properties"),
    WORLD("world.properties");

    private final String fileName;

    PropertiesFile(String fileName) {
        this.fileName = fileName;
    }

    public String fileName() {
        return fileName;
    }

    public static PropertiesFile from(String name) {
        for (PropertiesFile file : values()) {
            if (file.name().equalsIgnoreCase(name)) {
                return file;
            }
        }
        throw ApiException.notFound("No properties file " + name + ": use server or world");
    }
}
