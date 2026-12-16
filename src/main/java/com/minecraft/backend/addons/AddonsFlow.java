package com.minecraft.backend.addons;

import com.minecraft.backend.addons.filters.DeleteAddon;
import com.minecraft.backend.addons.filters.ListAddons;
import com.minecraft.backend.addons.filters.WriteAddon;
import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonList;
import com.minecraft.backend.addons.messages.AddonUpload;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The server's plugins (Paper) or mods (Fabric, Forge), loaded on its next start.
 * GET lists them; POST adds one; PUT replaces one; DELETE removes one.
 * Which files are acceptable is checked by the interface.
 */
@RestController
@RequestMapping("/api/servers")
public class AddonsFlow {

    private final Pipeline<String, AddonList> list;
    private final Pipeline<Request<AddonUpload>, Addon> write;
    private final Pipeline<Request<String>, AddonList> delete;

    public AddonsFlow(ResolveServer resolve, ListAddons listAddons, WriteAddon writeAddon, DeleteAddon deleteAddon) {
        this.list = Pipeline.from(resolve).then(listAddons);
        this.write = Pipeline.from(resolve.<AddonUpload>keeping()).then(writeAddon);
        this.delete = Pipeline.from(resolve.<String>keeping()).then(deleteAddon).then(listAddons);
    }

    @GetMapping("/{name}/addons")
    public AddonList list(@PathVariable String name) {
        return list.run(name);
    }

    @PostMapping("/{name}/addons")
    @ResponseStatus(HttpStatus.CREATED)
    public Addon add(@PathVariable String name, @RequestPart("file") MultipartFile file) {
        return write.run(new Request<>(name, new AddonUpload(null, file.getOriginalFilename(), file)));
    }

    @PutMapping("/{name}/addons/{file}")
    public Addon replace(@PathVariable String name, @PathVariable("file") String current,
            @RequestPart("file") MultipartFile file) {
        return write.run(new Request<>(name, new AddonUpload(current, file.getOriginalFilename(), file)));
    }

    @DeleteMapping("/{name}/addons/{file}")
    public AddonList delete(@PathVariable String name, @PathVariable("file") String file) {
        return delete.run(new Request<>(name, file));
    }
}
