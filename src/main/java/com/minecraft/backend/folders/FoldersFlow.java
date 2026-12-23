package com.minecraft.backend.folders;

import com.minecraft.backend.folders.filters.ListFolders;
import com.minecraft.backend.folders.filters.WriteFolder;
import com.minecraft.backend.folders.messages.Folder;
import com.minecraft.backend.folders.messages.FolderFile;
import com.minecraft.backend.folders.messages.FolderUpload;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.ServerLocks;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Whole folders of the data volume (configs, scripts), sent from the panel:
 * GET lists them, POST merges files into one, in batches the panel chooses.
 */
@RestController
@RequestMapping("/api/servers")
public class FoldersFlow {

    private final Pipeline<String, List<Folder>> list;
    private final Pipeline<Request<FolderUpload>, Folder> write;

    /**
     * Sending needs the server stopped, so it holds the server's lock: a start
     * cannot begin, and let mods run, while the files go in.
     */
    public FoldersFlow(ResolveServer resolve, ListFolders listFolders, WriteFolder writeFolder, ServerLocks locks) {
        this.list = Pipeline.from(resolve).then(listFolders);
        this.write = Pipeline.from(resolve.<FolderUpload>keeping())
                .then(locks.exclusive(job -> job.server().name(), writeFolder));
    }

    @GetMapping("/{name}/folders")
    public List<Folder> list(@PathVariable String name) {
        return list.run(name);
    }

    /** Multipart: one "file" and one "path" per file, in the same order. */
    @PostMapping("/{name}/folders/{folder}")
    public Folder send(@PathVariable String name, @PathVariable String folder,
            @RequestPart("file") List<MultipartFile> files, @RequestParam("path") List<String> paths) {
        if (files.size() != paths.size()) {
            throw ApiException.badRequest("Each file needs its path: got " + files.size()
                    + " files and " + paths.size() + " paths");
        }
        List<FolderFile> sent = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            sent.add(new FolderFile(paths.get(i), files.get(i)));
        }
        return write.run(new Request<>(name, new FolderUpload(folder, sent)));
    }
}
