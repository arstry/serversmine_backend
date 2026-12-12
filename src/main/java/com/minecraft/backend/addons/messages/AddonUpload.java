package com.minecraft.backend.addons.messages;

import org.springframework.core.io.InputStreamSource;

/**
 * A file to store among the server's plugins or mods.
 *
 * @param replaces the file it takes the place of, or null for a new one
 * @param fileName the name it is stored under
 */
public record AddonUpload(String replaces, String fileName, InputStreamSource content) {
}
