package com.minecraft.backend.shared;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/**
 * Keeps paths inside a server's data volume. The server's container writes
 * there too, so a plugin or mod can turn any folder or file into a symlink;
 * the backend runs as root and would follow it to its own files (compose
 * files, configs, the Docker socket). Every path into the volume goes through
 * here first.
 */
public final class DataPaths {

    private DataPaths() {
    }

    /**
     * The path with its links resolved, refused when it, or any link on the way
     * to it, ends outside the root. The part that does not exist yet is kept as
     * given: it can only be created inside the folder that does.
     */
    public static Path inside(Path root, Path path) {
        Path base = root.toAbsolutePath().normalize();
        Path target = path.toAbsolutePath().normalize();
        if (!Files.exists(base, LinkOption.NOFOLLOW_LINKS)) {
            // Nothing there yet that could link anywhere
            if (!target.startsWith(base)) {
                throw outside(path);
            }
            return target;
        }
        // The root may be reached through a link of its own: a path checked before starts at its real place
        Path realBase = real(base, path);
        if (!target.startsWith(base) && !target.startsWith(realBase)) {
            throw outside(path);
        }
        Path existing = target;
        while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
            existing = existing.getParent();
        }
        Path real = real(existing, path);
        if (!real.startsWith(realBase)) {
            throw outside(path);
        }
        return real.resolve(existing.relativize(target));
    }

    private static Path real(Path path, Path asked) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            // A link to something that does not exist: where it would lead is unknown
            throw outside(asked);
        }
    }

    private static ApiException outside(Path path) {
        return ApiException.forbidden(path.getFileName() + " leads outside the server's data volume");
    }
}
