package com.minecraft.backend.folders.messages;

import org.springframework.core.io.InputStreamSource;

/**
 * One file of a folder being sent.
 *
 * @param path    where it goes, relative to the folder, with / between names
 * @param content its bytes
 */
public record FolderFile(String path, InputStreamSource content) {
}
