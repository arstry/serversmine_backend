package com.minecraft.backend.folders.filters;

import com.minecraft.backend.folders.messages.Folder;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Server → the folders the panel may send, with what is in them now. Also
 * where the other folder filters check that a folder may be written.
 */
@Component
public class ListFolders implements Filter<Server, List<Folder>> {

    private final MinecraftSettings settings;

    public ListFolders(MinecraftSettings settings) {
        this.settings = settings;
    }

    @Override
    public List<Folder> apply(Server server) {
        return settings.servers().get(server.name()).folders().stream()
                .map(folder -> describe(server, folder))
                .toList();
    }

    /**
     * The folder, when the server lets the panel write it: one of its folders,
     * or its plugins or mods folder (a whole server pack sends that one too).
     */
    public static String writable(MinecraftSettings settings, Server server, String folder) {
        var own = settings.servers().get(server.name());
        if (folder == null || !(own.folders().contains(folder) || folder.equals(own.addonsDir()))) {
            throw ApiException.notFound("No folder " + folder + " to send on " + server.name()
                    + ": use one of " + own.folders() + " or " + own.addonsDir());
        }
        return folder;
    }

    public static Folder describe(Server server, String folder) {
        Path dir = server.dataDir().resolve(folder);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
            return new Folder(folder, 0, 0);
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            long[] totals = new long[2];
            walk.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).forEach(path -> {
                totals[0]++;
                totals[1] += path.toFile().length();
            });
            return new Folder(folder, totals[0], totals[1]);
        } catch (IOException | UncheckedIOException e) {
            throw ApiException.failed("Cannot read " + dir + ": " + e.getMessage());
        }
    }
}
