package com.minecraft.backend.addons.filters;

import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonList;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.VolumeFiles;
import com.minecraft.backend.shared.messages.Server;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Server → the files in its plugins or mods folder. Also where the other
 * addon filters find that folder and check the names in it. The server may
 * be running and changing the folder: it is read without following links.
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
        try (var dir = VolumeFiles.open(server.dataDir(), folder)) {
            if (dir == null) {
                return new AddonList(folder, List.of());
            }
            List<Addon> addons = dir.list().stream()
                    .filter(name -> !name.startsWith("."))
                    .map(name -> describe(dir, name))
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(addon -> addon.name().toLowerCase()))
                    .toList();
            return new AddonList(folder, addons);
        }
    }

    public static String folder(MinecraftSettings settings, Server server) {
        return settings.servers().get(server.name()).addonsDir();
    }

    /** A file directly in the folder: a bare name, nothing that leaves it. */
    public static String name(String name) {
        if (name == null || name.isBlank() || name.startsWith(".") || name.length() > 255
                || name.contains("/") || name.contains("\\") || name.chars().anyMatch(Character::isISOControl)) {
            throw ApiException.badRequest("Invalid file name: " + name);
        }
        return name;
    }

    /** The regular file with that name in the folder; null for anything else (folders, links). */
    static Addon describe(VolumeFiles.Dir dir, String name) {
        BasicFileAttributes attributes = dir.attributes(name);
        return attributes == null || !attributes.isRegularFile()
                ? null
                : new Addon(name, attributes.size(), attributes.lastModifiedTime().toInstant());
    }
}
