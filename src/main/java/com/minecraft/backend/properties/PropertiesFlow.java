package com.minecraft.backend.properties;

import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.LoadProperties;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.properties.messages.PropertiesFile;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/servers/{name}/properties/{server|world}: resolve → read the file.
 * PATCH: resolve → load the lines → set the keys in place → save.
 */
@RestController
@RequestMapping("/api/servers")
public class PropertiesFlow {

    private final Pipeline<Request<PropertiesFile>, Map<String, String>> read;
    private final Pipeline<Request<PropertiesChange>, Map<String, String>> update;

    public PropertiesFlow(
            ResolveServer resolve, ReadProperties readProperties,
            LoadProperties load, ApplyPropertyChanges apply, SaveProperties save) {
        this.read = Pipeline.from(resolve.<PropertiesFile>keeping()).then(readProperties);
        this.update = Pipeline.from(resolve.<PropertiesChange>keeping()).then(load).then(apply).then(save);
    }

    @GetMapping("/{name}/properties/{file}")
    public Map<String, String> read(@PathVariable String name, @PathVariable String file) {
        return read.run(new Request<>(name, PropertiesFile.from(file)));
    }

    /** Applies on the next start, when the server merges its properties again. */
    @PatchMapping("/{name}/properties/{file}")
    public Map<String, String> update(
            @PathVariable String name, @PathVariable String file, @RequestBody Map<String, String> values) {
        return update.run(new Request<>(name, new PropertiesChange(PropertiesFile.from(file), values)));
    }
}
