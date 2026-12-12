package com.minecraft.backend.difficulty;

import com.minecraft.backend.difficulty.filters.SendDifficulty;
import com.minecraft.backend.difficulty.filters.ValidateDifficulty;
import com.minecraft.backend.difficulty.messages.DifficultyChange;
import com.minecraft.backend.difficulty.messages.DifficultyResult;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.LoadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.properties.messages.PropertiesFile;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Request;
import java.util.Map;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PUT /api/servers/{name}/difficulty: validate → resolve → save it in
 * world.properties (with the properties flow's filters) → type it in the
 * console if the server runs.
 */
@RestController
@RequestMapping("/api/servers")
public class DifficultyFlow {

    private final Pipeline<Request<String>, DifficultyResult> pipeline;

    public DifficultyFlow(
            ValidateDifficulty validate, ResolveServer resolve,
            LoadProperties load, ApplyPropertyChanges apply, SaveProperties save, SendDifficulty send) {
        Filter<Job<PropertiesChange>, Map<String, String>> store = load.then(apply).then(save);
        Filter<Job<String>, Job<String>> storeLevel = job -> {
            store.apply(job.with(new PropertiesChange(PropertiesFile.WORLD, Map.of("difficulty", job.payload()))));
            return job;
        };
        this.pipeline = Pipeline.from(validate).then(resolve.<String>keeping()).then(storeLevel).then(send);
    }

    @PutMapping("/{name}/difficulty")
    public DifficultyResult change(@PathVariable String name, @RequestBody DifficultyChange change) {
        return pipeline.run(new Request<>(name, change.difficulty()));
    }

}
