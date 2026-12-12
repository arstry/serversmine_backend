package com.minecraft.backend.pipelines;

import com.minecraft.backend.filters.ApplyPropertyChanges;
import com.minecraft.backend.filters.LoadProperties;
import com.minecraft.backend.filters.MergeConfig;
import com.minecraft.backend.filters.ReadConfig;
import com.minecraft.backend.filters.ReadLogs;
import com.minecraft.backend.filters.ReadProperties;
import com.minecraft.backend.filters.ReadStatus;
import com.minecraft.backend.filters.ResolveServer;
import com.minecraft.backend.filters.RunCompose;
import com.minecraft.backend.filters.SaveProperties;
import com.minecraft.backend.filters.SendDifficulty;
import com.minecraft.backend.filters.ValidateDifficulty;
import com.minecraft.backend.filters.WriteConfig;
import com.minecraft.backend.messages.Action;
import com.minecraft.backend.messages.DifficultyResult;
import com.minecraft.backend.messages.Job;
import com.minecraft.backend.messages.PropertiesChange;
import com.minecraft.backend.messages.PropertiesFile;
import com.minecraft.backend.messages.Request;
import com.minecraft.backend.messages.ServerConfig;
import com.minecraft.backend.messages.ServerStatus;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.pipeline.Pipeline;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Every operation of the API as a chain of filters, built once at startup. */
@Configuration
public class Pipelines {

    @Bean
    Pipeline<String, ServerStatus> statusPipeline(ResolveServer resolve, ReadStatus readStatus) {
        return Pipeline.from(resolve).then(readStatus);
    }

    @Bean
    Pipeline<Request<Action>, ServerStatus> lifecyclePipeline(ResolveServer resolve, RunCompose runCompose, ReadStatus readStatus) {
        return Pipeline.from(resolve.<Action>keeping()).then(runCompose).then(readStatus);
    }

    @Bean
    Pipeline<Request<Integer>, List<String>> logsPipeline(ResolveServer resolve, ReadLogs readLogs) {
        return Pipeline.from(resolve.<Integer>keeping()).then(readLogs);
    }

    @Bean
    Pipeline<String, ServerConfig> readConfigPipeline(ResolveServer resolve, ReadConfig readConfig) {
        return Pipeline.from(resolve).then(readConfig);
    }

    @Bean
    Pipeline<Request<ServerConfig>, ServerConfig> updateConfigPipeline(
            ResolveServer resolve, MergeConfig mergeConfig, WriteConfig writeConfig) {
        return Pipeline.from(resolve.<ServerConfig>keeping()).then(mergeConfig).then(writeConfig);
    }

    @Bean
    Pipeline<Request<PropertiesFile>, Map<String, String>> readPropertiesPipeline(
            ResolveServer resolve, ReadProperties readProperties) {
        return Pipeline.from(resolve.<PropertiesFile>keeping()).then(readProperties);
    }

    @Bean
    Pipeline<Request<PropertiesChange>, Map<String, String>> updatePropertiesPipeline(
            ResolveServer resolve, LoadProperties load, ApplyPropertyChanges apply, SaveProperties save) {
        return Pipeline.from(resolve.<PropertiesChange>keeping()).then(load).then(apply).then(save);
    }

    /** Saves the level in world.properties, then types it in the console if the server runs. */
    @Bean
    Pipeline<Request<String>, DifficultyResult> difficultyPipeline(
            ValidateDifficulty validate, ResolveServer resolve,
            LoadProperties load, ApplyPropertyChanges apply, SaveProperties save, SendDifficulty send) {
        Filter<Job<PropertiesChange>, Map<String, String>> store = load.then(apply).then(save);
        Filter<Job<String>, Job<String>> storeLevel = job -> {
            store.apply(job.with(new PropertiesChange(PropertiesFile.WORLD, Map.of("difficulty", job.payload()))));
            return job;
        };
        return Pipeline.from(validate).then(resolve.<String>keeping()).then(storeLevel).then(send);
    }
}
