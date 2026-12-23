package com.minecraft.backend.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.config.messages.ServerConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

/** What a plugin or mod could link to: a backend file outside the data volume. */
class VolumeFilesTest {

    private static final ServerConfig OWNER = new ServerConfig(Map.of(), Map.of());

    @TempDir
    Path root;

    private Path data;
    private Path secret;
    private Path outside;

    @BeforeEach
    void setUp() throws Exception {
        data = Files.createDirectories(root.resolve("data"));
        outside = Files.createDirectories(root.resolve("backend"));
        secret = Files.writeString(outside.resolve("auth.properties"), "password=hash\n");
    }

    @Test
    void refusesToReadThroughALinkedFileOrFolder() throws Exception {
        Files.createSymbolicLink(data.resolve("server.properties"), secret);
        Files.createSymbolicLink(data.resolve("world"), outside);

        try (var top = VolumeFiles.root(data)) {
            assertThatThrownBy(() -> top.lines("server.properties")).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.status()).isEqualTo(HttpStatus.FORBIDDEN));
            assertThatThrownBy(() -> top.dir("world")).isInstanceOfSatisfying(ApiException.class,
                    e -> assertThat(e.status()).isEqualTo(HttpStatus.FORBIDDEN));
        }
        assertThatThrownBy(() -> VolumeFiles.open(data, "world/stats")).isInstanceOf(ApiException.class);
    }

    @Test
    void writingReplacesALinkInsteadOfFollowingIt() throws Exception {
        Files.createSymbolicLink(data.resolve("world.properties"), secret);

        try (var top = VolumeFiles.root(data)) {
            top.write("world.properties", "difficulty=easy\n", OWNER);
        }

        assertThat(Files.isSymbolicLink(data.resolve("world.properties"))).isFalse();
        assertThat(Files.readString(data.resolve("world.properties"))).isEqualTo("difficulty=easy\n");
        assertThat(Files.readString(secret)).isEqualTo("password=hash\n");
    }

    @Test
    void aFolderSwappedForALinkAfterOpeningIsNotFollowed() throws Exception {
        Files.createDirectories(data.resolve("plugins"));

        try (var plugins = VolumeFiles.open(data, "plugins")) {
            // The race: the running server moves the folder away and links its name outside
            Files.move(data.resolve("plugins"), data.resolve("moved"));
            Files.createSymbolicLink(data.resolve("plugins"), outside);

            plugins.write("new.jar", "jar", OWNER);
            assertThat(plugins.delete("auth.properties")).isFalse();
        }

        assertThat(data.resolve("moved/new.jar")).hasContent("jar");
        assertThat(outside.resolve("new.jar")).doesNotExist();
        assertThat(secret).exists();
    }

    @Test
    void deletingALinkRemovesOnlyTheLink() throws Exception {
        Files.createDirectories(data.resolve("plugins"));
        Files.createSymbolicLink(data.resolve("plugins/auth.jar"), secret);

        try (var plugins = VolumeFiles.open(data, "plugins")) {
            assertThat(plugins.delete("auth.jar")).isTrue();
        }

        assertThat(data.resolve("plugins/auth.jar")).doesNotExist();
        assertThat(secret).exists();
    }

    @Test
    void refusesNamesThatLeaveTheFolder() {
        assertThatThrownBy(() -> VolumeFiles.open(data, "../backend")).isInstanceOf(ApiException.class);
        try (var top = VolumeFiles.root(data)) {
            assertThatThrownBy(() -> top.readText("../backend/auth.properties")).isInstanceOf(ApiException.class);
        }
    }
}
