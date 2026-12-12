package com.minecraft.backend.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.seed.filters.SeedServer;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.filters.ResolveServer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeedServerTest {

    @TempDir
    Path root;

    @Test
    void fillsEmptyVolumesFromTheImage() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();

        assertThat(fx.server.configFile()).exists();
        assertThat(Files.readString(fx.server.dataDir().resolve("world.properties"))).contains("difficulty=easy");
    }

    @Test
    void neverReplacesWhatTheVolumesAlreadyHave() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        Files.writeString(fx.server.dataDir().resolve("world.properties"), "difficulty=hard\n");

        new SeedServer(fx.readConfig()).apply(fx.server);

        assertThat(Files.readString(fx.server.dataDir().resolve("world.properties"))).isEqualTo("difficulty=hard\n");
    }

    @Test
    void rejectsServersTheSettingsDoNotList() throws Exception {
        Fixtures fx = new Fixtures(root);

        assertThatThrownBy(() -> new ResolveServer(fx.settings).apply("forge"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("forge");
    }
}
