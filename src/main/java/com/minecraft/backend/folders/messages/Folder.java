package com.minecraft.backend.folders.messages;

/**
 * One folder of a server's data volume that the panel may send whole.
 *
 * @param name  its name in the data volume, e.g. config
 * @param files regular files in it, at any depth; 0 before it exists
 * @param size  their total size in bytes
 */
public record Folder(String name, long files, long size) {
}
