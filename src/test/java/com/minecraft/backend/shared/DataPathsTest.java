package com.minecraft.backend.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

class DataPathsTest {

    @TempDir
    Path root;

    private Path data;
    private Path outside;

    @BeforeEach
    void setUp() throws Exception {
        data = Files.createDirectories(root.resolve("data"));
        outside = Files.createDirectories(root.resolve("home"));
        Files.writeString(outside.resolve("docker-compose.yml"), "services: {}\n");
    }

    private static void assertRefused(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void keepsPathsInsideTheRoot() throws Exception {
        Files.createDirectories(data.resolve("plugins"));

        assertThat(DataPaths.inside(data, data.resolve("plugins/a.jar")))
                .isEqualTo(data.toRealPath().resolve("plugins/a.jar"));
        assertThat(DataPaths.inside(data, data.resolve("new/folder/file")))
                .isEqualTo(data.toRealPath().resolve("new/folder/file"));
    }

    @Test
    void refusesPathsThatClimbOut() {
        assertRefused(() -> DataPaths.inside(data, data.resolve("../home/docker-compose.yml")));
    }

    @Test
    void refusesAFolderLinkedOutside() throws Exception {
        Files.createSymbolicLink(data.resolve("plugins"), outside);

        assertRefused(() -> DataPaths.inside(data, data.resolve("plugins/docker-compose.yml")));
        assertRefused(() -> DataPaths.inside(data, data.resolve("plugins/new.jar")));
    }

    @Test
    void refusesAFileLinkedOutside() throws Exception {
        Files.createSymbolicLink(data.resolve("server.properties"), outside.resolve("docker-compose.yml"));

        assertRefused(() -> DataPaths.inside(data, data.resolve("server.properties")));
    }

    @Test
    void refusesADanglingLink() throws Exception {
        Files.createSymbolicLink(data.resolve("world"), root.resolve("gone"));

        assertRefused(() -> DataPaths.inside(data, data.resolve("world")));
    }

    @Test
    void followsLinksThatStayInside() throws Exception {
        Files.createDirectories(data.resolve("real"));
        Files.createSymbolicLink(data.resolve("world"), data.resolve("real"));

        assertThat(DataPaths.inside(data, data.resolve("world/level.dat")))
                .isEqualTo(data.toRealPath().resolve("real/level.dat"));
    }

    @Test
    void acceptsARootReachedThroughALink() throws Exception {
        Path linked = Files.createSymbolicLink(root.resolve("linked"), data);
        Path checked = DataPaths.inside(linked, linked.resolve("world"));

        // A path checked once can be checked again from its real place
        assertThat(DataPaths.inside(linked, checked.resolve("stats"))).isEqualTo(data.toRealPath().resolve("world/stats"));
    }
}
