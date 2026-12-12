package com.minecraft.backend.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.seed.filters.EnableRcon;
import com.minecraft.backend.shared.Fixtures;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnableRconTest {

    @TempDir
    Path root;

    @Test
    void turnsRconOnWithANewPasswordAndKeepsItAfterwards() throws Exception {
        Fixtures fx = new Fixtures(root).seeded();
        Path file = fx.server.dataDir().resolve("server.properties");
        Files.writeString(file, "# Server\nenable-rcon=false\nmotd=Hi\nrcon.password=\nrcon.port=25575\n");
        EnableRcon enable = new EnableRcon(new ApplyPropertyChanges(), new SaveProperties(fx.readConfig()));

        enable.apply(fx.server);
        var first = ReadProperties.parse(ReadProperties.lines(file));
        enable.apply(fx.server);
        var second = ReadProperties.parse(ReadProperties.lines(file));

        assertThat(first).containsEntry("enable-rcon", "true")
                .containsEntry("broadcast-rcon-to-ops", "false")
                .containsEntry("rcon.port", "25575")
                .containsEntry("motd", "Hi");
        assertThat(first.get("rcon.password")).hasSize(36);
        assertThat(second.get("rcon.password")).isEqualTo(first.get("rcon.password"));
        assertThat(Files.readAllLines(file).getFirst()).isEqualTo("# Server");
    }
}
