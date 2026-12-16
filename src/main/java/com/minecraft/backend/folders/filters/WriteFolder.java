package com.minecraft.backend.folders.filters;

import com.minecraft.backend.config.messages.ServerConfig;
import com.minecraft.backend.folders.messages.Folder;
import com.minecraft.backend.folders.messages.FolderFile;
import com.minecraft.backend.folders.messages.FolderUpload;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.DataFiles;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.filters.ReadConfig;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Files → merged into one folder of the data volume, owned by the server's
 * user, like {@code cp -r}: new files are created, existing ones replaced.
 * Only while the server is stopped: mods read their configs on start and may
 * write them back on stop. Each path stays inside the folder and never goes
 * through a link.
 */
@Component
public class WriteFolder implements Filter<Job<FolderUpload>, Folder> {

    private static final int MAX_PATH = 1024;
    private static final int MAX_DEPTH = 32;
    private static final int MAX_NAME = 255;

    private final MinecraftSettings settings;
    private final ReadStatus readStatus;
    private final ReadConfig readConfig;

    public WriteFolder(MinecraftSettings settings, ReadStatus readStatus, ReadConfig readConfig) {
        this.settings = settings;
        this.readStatus = readStatus;
        this.readConfig = readConfig;
    }

    @Override
    public Folder apply(Job<FolderUpload> job) {
        Server server = job.server();
        FolderUpload upload = job.payload();
        String folder = ListFolders.writable(settings, server, upload.folder());
        if (upload.files().isEmpty()) {
            throw ApiException.badRequest("No files to send to " + folder);
        }
        // Every path is checked before anything is written
        List<Path> targets = upload.files().stream()
                .map(file -> target(server, folder, file.path()))
                .toList();
        if (readStatus.apply(server).running()) {
            throw ApiException.conflict("Stop " + server.name() + " before sending " + folder
                    + "/: mods read their configs on start and may write them back on stop");
        }

        ServerConfig config = readConfig.apply(server);
        Path root = server.dataDir().resolve(folder);
        for (int i = 0; i < targets.size(); i++) {
            Path target = targets.get(i);
            FolderFile file = upload.files().get(i);
            refuseLinks(server.dataDir(), target);
            try {
                DataFiles.write(target, file.content().getInputStream());
            } catch (IOException e) {
                throw ApiException.failed("Cannot store " + folder + "/" + file.path() + ": " + e.getMessage());
            }
            for (Path path = target; path.startsWith(root); path = path.getParent()) {
                DataFiles.adopt(path, config);
            }
        }
        return ListFolders.describe(server, folder);
    }

    /** Where a relative path lands: plain names only, nothing that leaves the folder. */
    static Path target(Server server, String folder, String path) {
        if (path == null || path.isEmpty() || path.length() > MAX_PATH) {
            throw ApiException.badRequest("Invalid path in " + folder + "/: " + path);
        }
        String[] names = path.split("/", -1);
        if (names.length > MAX_DEPTH) {
            throw ApiException.badRequest("Path too deep in " + folder + "/: " + path);
        }
        Path target = server.dataDir().resolve(folder);
        for (String name : names) {
            if (name.isEmpty() || name.equals(".") || name.equals("..") || name.length() > MAX_NAME
                    || name.contains("\\") || name.chars().anyMatch(Character::isISOControl)) {
                throw ApiException.badRequest("Invalid path in " + folder + "/: " + path);
            }
            target = target.resolve(name);
        }
        return target;
    }

    /**
     * The volume is also written by the server, so a folder in the way may be a
     * link by now: refuse instead of following it out of the volume.
     */
    private static void refuseLinks(Path dataDir, Path target) {
        for (Path path = target; path.startsWith(dataDir) && !path.equals(dataDir); path = path.getParent()) {
            if (Files.isSymbolicLink(path)) {
                throw ApiException.badRequest(dataDir.relativize(path) + " is a link: nothing was written through it");
            }
            if (path != target && Files.exists(path) && !Files.isDirectory(path)) {
                throw ApiException.conflict(dataDir.relativize(path) + " is a file, not a folder");
            }
        }
    }
}
