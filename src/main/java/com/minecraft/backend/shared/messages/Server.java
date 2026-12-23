package com.minecraft.backend.shared.messages;

import com.minecraft.backend.shared.DataPaths;
import java.nio.file.Path;

/**
 * Where one server's files are.
 *
 * @param home       compose file, Dockerfile and seeds, shipped in the backend image
 * @param configFile its config.json, in the config volume
 * @param dataDir    its data volume, the same one the server container mounts
 */
public record Server(String name, Path home, Path configFile, Path dataDir) {

    /** A file or folder of the data volume, by its path in it; refused if a link leads it out. */
    public Path inData(String relative) {
        return inData(dataDir.resolve(relative));
    }

    /** A path already under the data volume, checked the same way. */
    public Path inData(Path path) {
        return DataPaths.inside(dataDir, path);
    }
}
