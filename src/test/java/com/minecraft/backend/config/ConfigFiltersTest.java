package com.minecraft.backend.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.config.filters.MergeConfig;
import com.minecraft.backend.config.filters.WriteConfig;
import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.ServerConfig;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigFiltersTest {

    @TempDir
    Path root;

    @Test
    void mergesKnownKeysAndSavesTheWholeConfig() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var update = Pipeline.from(new MergeConfig(fx.readConfig())).then(new WriteConfig(Fixtures.JSON));

        ServerConfig saved = update.run(new Job<>(fx.server,
                new ServerConfig(Map.of("PAPER_VERSION", "26.4"), Map.of("HOST_PORT", "25570"))));

        assertThat(saved.build()).containsEntry("PAPER_VERSION", "26.4").containsEntry("JAVA_VERSION", "25");
        assertThat(saved.env()).containsEntry("HOST_PORT", "25570").containsKey("PUID");
        assertThat(fx.readConfig().apply(fx.server)).isEqualTo(saved);
    }

    @Test
    void rejectsKeysTheConfigDoesNotHave() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();

        assertThatThrownBy(() -> new MergeConfig(fx.readConfig()).apply(new Job<>(fx.server,
                new ServerConfig(Map.of("NOT_A_KEY", "x"), Map.of()))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("NOT_A_KEY");
    }
}
