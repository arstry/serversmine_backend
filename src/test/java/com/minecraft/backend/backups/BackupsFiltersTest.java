package com.minecraft.backend.backups;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.backups.filters.CreateBackup;
import com.minecraft.backend.backups.filters.FindBackup;
import com.minecraft.backend.backups.filters.ListBackups;
import com.minecraft.backend.backups.filters.RestoreBackup;
import com.minecraft.backend.backups.messages.Backup;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.status.filters.ReadStatus;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupsFiltersTest {

    @TempDir
    Path root;

    private Fixtures fx;
    private Path backups;
    private Path world;
    private final List<String> typed = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        fx = new Fixtures(root).seeded();
        backups = root.resolve("backup");
        Files.writeString(fx.server.dataDir().resolve("server.properties"),
                "level-name=world\nenable-rcon=true\nrcon.password=secret\nrcon.port=25575\n");
        world = fx.server.dataDir().resolve("world");
        Files.createDirectories(world.resolve("region"));
        Files.writeString(world.resolve("level.dat"), "original");
        Files.writeString(world.resolve("region/r.0.0.mca"), "chunks");
        Files.writeString(world.resolve("session.lock"), "lock");
    }

    private ReadStatus status(String state) {
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "{\"State\":\"" + state + "\"}", ""));
        return new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON);
    }

    private CreateBackup create(String state) {
        return new CreateBackup(backups, status(state), (host, port, password, command) -> {
            typed.add(command);
            return "";
        });
    }

    @Test
    void zipsTheWorldWithoutTheLockFile() throws Exception {
        Backup backup = create("exited").apply(fx.server);

        assertThat(backup.name()).matches("world-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}\\.zip");
        assertThat(typed).isEmpty();
        try (ZipFile zip = new ZipFile(backups.resolve("paper").resolve(backup.name()).toFile())) {
            assertThat(zip.stream().map(ZipEntry::getName))
                    .contains("world/", "world/level.dat", "world/region/r.0.0.mca")
                    .doesNotContain("world/session.lock");
        }
        assertThat(new ListBackups(backups).apply(fx.server)).extracting(Backup::name).containsExactly(backup.name());
    }

    @Test
    void flushesAndPausesSavingWhileTheServerRuns() {
        create("running").apply(fx.server);
        assertThat(typed).containsExactly("save-off", "save-all flush", "save-on");
    }

    @Test
    void refusesWithoutAWorld() throws Exception {
        Files.writeString(fx.server.dataDir().resolve("server.properties"), "level-name=nothing\n");
        assertThatThrownBy(() -> create("exited").apply(fx.server))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("No world to back up yet");
    }

    @Test
    void findsOnlyItsOwnBackups() {
        var find = new FindBackup(backups);
        assertThatThrownBy(() -> find.apply(new Job<>(fx.server, "../paper.json")))
                .hasMessageContaining("Not a backup name");
        assertThatThrownBy(() -> find.apply(new Job<>(fx.server, "world-2026-01-01_00-00-00.zip")))
                .hasMessageContaining("No backup");
    }

    @Test
    void restoresAVersionInPlaceOfTheCurrentWorld() throws Exception {
        Backup backup = create("exited").apply(fx.server);
        Files.writeString(world.resolve("level.dat"), "changed");
        Files.writeString(world.resolve("new-file"), "later");

        Path file = new FindBackup(backups).apply(new Job<>(fx.server, backup.name())).payload();
        new RestoreBackup(status("exited"), fx.readConfig()).apply(new Job<>(fx.server, file));

        assertThat(Files.readString(world.resolve("level.dat"))).isEqualTo("original");
        assertThat(world.resolve("new-file")).doesNotExist();
        try (var left = Files.list(fx.server.dataDir())) {
            assertThat(left.map(path -> path.getFileName().toString())).noneMatch(name -> name.startsWith("."));
        }
    }

    @Test
    void refusesToRestoreWhileRunning() throws Exception {
        Backup backup = create("exited").apply(fx.server);
        Path file = backups.resolve("paper").resolve(backup.name());
        assertThatThrownBy(() -> new RestoreBackup(status("running"), fx.readConfig()).apply(new Job<>(fx.server, file)))
                .hasMessageContaining("Stop paper before restoring");
        assertThat(Files.readString(world.resolve("level.dat"))).isEqualTo("original");
    }

    @Test
    void keepsTheWorldWhenTheZipTriesToLeaveIt() throws Exception {
        Path evil = Files.createDirectories(backups.resolve("paper")).resolve("world-2026-01-01_00-00-00.zip");
        try (OutputStream out = Files.newOutputStream(evil); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("../server.properties"));
            zip.write("hacked".getBytes());
            zip.closeEntry();
        }
        assertThatThrownBy(() -> new RestoreBackup(status("exited"), fx.readConfig()).apply(new Job<>(fx.server, evil)))
                .hasMessageContaining("Not a world backup");
        assertThat(Files.readString(world.resolve("level.dat"))).isEqualTo("original");
        assertThat(Files.readString(fx.server.dataDir().resolve("server.properties"))).contains("level-name=world");
    }

    @Test
    void leavesLinksOutOfTheZip() throws Exception {
        Files.createSymbolicLink(world.resolve("config.json"), fx.server.configFile());

        Backup backup = create("exited").apply(fx.server);

        try (ZipFile zip = new ZipFile(backups.resolve("paper").resolve(backup.name()).toFile())) {
            assertThat(zip.getEntry("world/config.json")).isNull();
            assertThat(zip.getEntry("world/level.dat")).isNotNull();
        }
    }

    @Test
    void refusesAWorldLinkedOutsideTheVolume() throws Exception {
        Files.writeString(fx.server.dataDir().resolve("server.properties"), "level-name=elsewhere\n");
        Files.createSymbolicLink(fx.server.dataDir().resolve("elsewhere"), fx.server.home());

        assertThatThrownBy(() -> create("exited").apply(fx.server))
                .isInstanceOf(ApiException.class);
    }
}
