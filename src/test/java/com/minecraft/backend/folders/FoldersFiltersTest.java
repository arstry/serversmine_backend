package com.minecraft.backend.folders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.folders.filters.ListFolders;
import com.minecraft.backend.folders.filters.WriteFolder;
import com.minecraft.backend.folders.messages.Folder;
import com.minecraft.backend.folders.messages.FolderFile;
import com.minecraft.backend.folders.messages.FolderUpload;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.status.filters.ReadStatus;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;

class FoldersFiltersTest {

    @TempDir
    Path root;

    private Fixtures fx;

    @BeforeEach
    void setUp() throws Exception {
        fx = new Fixtures(root).seeded();
    }

    private WriteFolder write(String state) {
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "{\"State\":\"" + state + "\"}", ""));
        return new WriteFolder(fx.settings, new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON),
                fx.readConfig());
    }

    private static FolderFile file(String path, String content) {
        return new FolderFile(path, new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)));
    }

    private Job<FolderUpload> upload(String folder, FolderFile... files) {
        return new Job<>(fx.server, new FolderUpload(folder, List.of(files)));
    }

    private Path data(String path) {
        return fx.server.dataDir().resolve(path);
    }

    @Test
    void listsTheServersFoldersEvenBeforeTheyExist() {
        assertThat(new ListFolders(fx.settings).apply(fx.server))
                .containsExactly(new Folder("plugins", 0, 0), new Folder("config", 0, 0));
    }

    @Test
    void mergesTheFilesLikeCopyingTheFolder() throws Exception {
        Files.createDirectories(data("config/kept"));
        Files.writeString(data("config/kept/old.toml"), "kept");
        Files.writeString(data("config/mod.toml"), "old");

        Folder folder = write("exited").apply(upload("config",
                file("mod.toml", "new"), file("deep/inside/other.json", "{}")));

        assertThat(Files.readString(data("config/mod.toml"))).isEqualTo("new");
        assertThat(Files.readString(data("config/deep/inside/other.json"))).isEqualTo("{}");
        assertThat(Files.readString(data("config/kept/old.toml"))).isEqualTo("kept");
        assertThat(folder).isEqualTo(new Folder("config", 3, 9));
    }

    @Test
    void sendsThePluginsOrModsFolderToo() throws Exception {
        write("exited").apply(upload("plugins", file("Essentials/config.yml", "a: 1")));

        assertThat(Files.readString(data("plugins/Essentials/config.yml"))).isEqualTo("a: 1");
    }

    @Test
    void refusesAFolderTheServerDoesNotList() {
        assertThatThrownBy(() -> write("exited").apply(upload("world", file("level.dat", "x"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(data("world/level.dat")).doesNotExist();
    }

    @Test
    void refusesPathsThatLeaveTheFolderAndWritesNothing() {
        for (String path : List.of("../server.properties", "/etc/passwd", "a//b", "a/./b", "a\\b", "", "a/")) {
            assertThatThrownBy(() -> write("exited").apply(upload("config", file("ok.toml", "ok"), file(path, "x"))))
                    .as(path)
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThat(data("config/ok.toml")).doesNotExist();
    }

    @Test
    void refusesALinkInTheWay() throws Exception {
        Path outside = Files.createDirectories(root.resolve("outside"));
        Files.createSymbolicLink(data("config"), outside);

        assertThatThrownBy(() -> write("exited").apply(upload("config", file("mod.toml", "x"))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("is a link");
        assertThat(outside.resolve("mod.toml")).doesNotExist();
    }

    @Test
    void waitsForTheServerToStop() {
        assertThatThrownBy(() -> write("running").apply(upload("config", file("mod.toml", "x"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(data("config/mod.toml")).doesNotExist();
    }
}
