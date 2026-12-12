package com.minecraft.backend.shared.messages;

import java.nio.file.Path;

/**
 * Where one server's files are.
 *
 * @param home       compose file, Dockerfile and seeds, shipped in the backend image
 * @param configFile its config.json, in the config volume
 * @param dataDir    its data volume, the same one the server container mounts
 */
public record Server(String name, Path home, Path configFile, Path dataDir) {
}
