package com.minecraft.backend.addons.filters;

import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonList;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.messages.Server;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Server → the files in its plugins or mods folder. Also where the other
 * addon filters find that folder and the files in it.
 */
@Component
public class ListAddons implements Filter<Server, AddonList> {

    private final MinecraftSettings settings;

    public ListAddons(MinecraftSettings settings) {
        this.settings = settings;
    }

    @Override
    public AddonList apply(Server server) {
        String folder = folder(settings, server);
        Path dir = server.inData(folder);
        if (!Files.isDirectory(dir)) {
            return new AddonList(folder, List.of());
        }
        try (Stream<Path> files = Files.list(dir)) {
            List<Addon> addons = files
                    .filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .filter(file -> !file.getFileName().toString().startsWith("."))
                    .map(ListAddons::describe)
                    .sorted(Comparator.comparing(addon -> addon.name().toLowerCase()))
                    .toList();
            return new AddonList(folder, addons);
        } catch (IOException e) {
            throw ApiException.failed("Cannot list " + dir + ": " + e.getMessage());
        }
    }

    public static String folder(MinecraftSettings settings, Server server) {
        return settings.servers().get(server.name()).addonsDir();
    }

    /** A file directly in the folder: a bare name, and no link that leads out of the data volume. */
    public static Path file(MinecraftSettings settings, Server server, String name) {
        if (name == null || name.isBlank() || name.startsWith(".") || name.length() > 255
                || name.contains("/") || name.contains("\\") || name.chars().anyMatch(Character::isISOControl)) {
            throw ApiException.badRequest("Invalid file name: " + name);
        }
        return server.inData(server.dataDir().resolve(folder(settings, server)).resolve(name));
    }

    static Addon describe(Path file) {
        try {
            return new Addon(file.getFileName().toString(), Files.size(file),
                    Files.getLastModifiedTime(file).toInstant());
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
    }
}
