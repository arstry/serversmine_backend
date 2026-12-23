package com.minecraft.backend.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.LoadProperties;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.properties.messages.PropertiesFile;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.messages.Job;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PropertiesFiltersTest {

    @TempDir
    Path root;

    @Test
    void setsKeysInPlaceKeepsCommentsAndAppendsNewOnes() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        var update = Pipeline.from(new LoadProperties())
                .then(new ApplyPropertyChanges())
                .then(new SaveProperties(fx.readConfig()));
        Map<String, String> values = new LinkedHashMap<>();
        values.put("difficulty", "hard");
        values.put("pvp", "false");

        Map<String, String> result = update.run(new Job<>(fx.server, new PropertiesChange(PropertiesFile.WORLD, values)));

        assertThat(result).containsExactly(Map.entry("difficulty", "hard"), Map.entry("pvp", "false"));
        assertThat(Files.readString(fx.server.dataDir().resolve("world.properties")))
                .isEqualTo("# World\ndifficulty=hard\npvp=false\n");
        assertThat(new ReadProperties().apply(new Job<>(fx.server, PropertiesFile.WORLD))).isEqualTo(result);
    }

    @Test
    void readsAMissingFileAsEmpty() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();

        assertThat(new ReadProperties().apply(new Job<>(fx.server, PropertiesFile.SERVER))).isEmpty();
    }

    @Test
    void rejectsValuesThatWouldBreakTheFile() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();

        assertThatThrownBy(() -> new LoadProperties().apply(new Job<>(fx.server,
                new PropertiesChange(PropertiesFile.WORLD, Map.of("motd", "two\nlines")))))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void refusesAFileLinkedOutsideTheVolume() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        Path world = fx.server.dataDir().resolve("world.properties");
        Files.delete(world);
        Files.createSymbolicLink(world, fx.server.home().resolve("docker-compose.yml"));
        var update = Pipeline.from(new LoadProperties())
                .then(new ApplyPropertyChanges())
                .then(new SaveProperties(fx.readConfig()));

        assertThatThrownBy(() -> new ReadProperties().apply(new Job<>(fx.server, PropertiesFile.WORLD)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> update.run(new Job<>(fx.server,
                new PropertiesChange(PropertiesFile.WORLD, Map.of("pvp", "false")))))
                .isInstanceOf(ApiException.class);
        assertThat(Files.readString(fx.server.home().resolve("docker-compose.yml"))).isEqualTo("services: {}\n");
    }
}
