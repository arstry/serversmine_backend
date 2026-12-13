package com.minecraft.backend.backups;

import com.minecraft.backend.backups.filters.CreateBackup;
import com.minecraft.backend.backups.filters.FindBackup;
import com.minecraft.backend.backups.filters.ListBackups;
import com.minecraft.backend.backups.filters.RestoreBackup;
import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.ServerLocks;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Request;
import com.minecraft.backend.shared.messages.Server;
import java.nio.file.Path;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Versions of the server's world, kept in its own backup volume. GET lists
 * them; POST makes a new one; GET one downloads it; POST restore puts it in
 * place of the current world (server stopped). Making and restoring wait for
 * no one: they are refused while another action runs on the server.
 */
@RestController
@RequestMapping("/api/servers")
public class BackupsFlow {

    private final Pipeline<String, List<Backup>> list;
    private final Pipeline<String, Backup> create;
    private final Pipeline<Request<String>, Job<Path>> find;
    private final Pipeline<Request<String>, Backup> restore;

    public BackupsFlow(ResolveServer resolve, ListBackups listBackups, CreateBackup createBackup,
            FindBackup findBackup, RestoreBackup restoreBackup, ServerLocks locks) {
        this.list = Pipeline.from(resolve).then(listBackups);
        this.create = Pipeline.from(resolve).then(locks.exclusive(Server::name, createBackup));
        this.find = Pipeline.from(resolve.<String>keeping()).then(findBackup);
        this.restore = Pipeline.from(resolve.<String>keeping()).then(findBackup)
                .then(locks.exclusive(job -> job.server().name(), restoreBackup));
    }

    @GetMapping("/{name}/backups")
    public List<Backup> list(@PathVariable String name) {
        return list.run(name);
    }

    @PostMapping("/{name}/backups")
    @ResponseStatus(HttpStatus.CREATED)
    public Backup create(@PathVariable String name) {
        return create.run(name);
    }

    @GetMapping("/{name}/backups/{file}")
    public ResponseEntity<FileSystemResource> download(@PathVariable String name, @PathVariable String file) {
        Path zip = find.run(new Request<>(name, file)).payload();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name + "-" + file).build().toString())
                .body(new FileSystemResource(zip));
    }

    @PostMapping("/{name}/backups/{file}/restore")
    public Backup restore(@PathVariable String name, @PathVariable String file) {
        return restore.run(new Request<>(name, file));
    }
}
