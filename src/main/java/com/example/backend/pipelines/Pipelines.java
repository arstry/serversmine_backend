package com.example.backend.pipelines;

import com.example.backend.filters.ApplyPropertyChanges;
import com.example.backend.filters.LoadProperties;
import com.example.backend.filters.MergeConfig;
import com.example.backend.filters.ReadConfig;
import com.example.backend.filters.ReadLogs;
import com.example.backend.filters.ReadProperties;
import com.example.backend.filters.ReadStatus;
import com.example.backend.filters.ResolveServer;
import com.example.backend.filters.RunCompose;
import com.example.backend.filters.SaveProperties;
import com.example.backend.filters.SendDifficulty;
import com.example.backend.filters.ValidateDifficulty;
import com.example.backend.filters.WriteConfig;
import com.example.backend.messages.Action;
import com.example.backend.messages.DifficultyResult;
import com.example.backend.messages.Job;
import com.example.backend.messages.PropertiesChange;
import com.example.backend.messages.PropertiesFile;
import com.example.backend.messages.Request;
import com.example.backend.messages.ServerConfig;
import com.example.backend.messages.ServerStatus;
import com.example.backend.pipeline.Filter;
import com.example.backend.pipeline.Pipeline;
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
