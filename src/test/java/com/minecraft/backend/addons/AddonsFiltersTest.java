package com.minecraft.backend.addons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.addons.filters.DeleteAddon;
import com.minecraft.backend.addons.filters.ListAddons;
import com.minecraft.backend.addons.filters.WriteAddon;
import com.minecraft.backend.addons.messages.Addon;
import com.minecraft.backend.addons.messages.AddonUpload;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.messages.Job;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;

class AddonsFiltersTest {

    @TempDir
    Path root;

    private Fixtures fx;
    private ListAddons list;
    private WriteAddon write;
    private DeleteAddon delete;

    @BeforeEach
    void setUp() throws Exception {
        fx = new Fixtures(root).seeded();
        list = new ListAddons(fx.settings);
        write = new WriteAddon(fx.settings, fx.readConfig());
        delete = new DeleteAddon(fx.settings);
    }

    private Job<AddonUpload> upload(String replaces, String name, String content) {
        return new Job<>(fx.server, new AddonUpload(replaces, name,
                new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8))));
    }

    private Path plugins() {
        return fx.server.dataDir().resolve("plugins");
    }

    @Test
    void listsNothingBeforeTheFolderExists() {
        var addons = list.apply(fx.server);

        assertThat(addons.folder()).isEqualTo("plugins");
        assertThat(addons.files()).isEmpty();
    }

    @Test
    void storesANewFileAndListsIt() throws Exception {
        Addon added = write.apply(upload(null, "Essentials.jar", "jar"));

        assertThat(added.name()).isEqualTo("Essentials.jar");
        assertThat(added.size()).isEqualTo(3);
        assertThat(Files.readString(plugins().resolve("Essentials.jar"))).isEqualTo("jar");
        assertThat(list.apply(fx.server).files()).extracting(Addon::name).containsExactly("Essentials.jar");
    }

    @Test
    void refusesANewFileWithAnExistingName() {
        write.apply(upload(null, "a.jar", "1"));

        assertThatThrownBy(() -> write.apply(upload(null, "a.jar", "2")))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void replacesAFileUnderTheNewName() throws Exception {
        write.apply(upload(null, "plugin-1.0.jar", "old"));

        write.apply(upload("plugin-1.0.jar", "plugin-2.0.jar", "new"));

        assertThat(list.apply(fx.server).files()).extracting(Addon::name).containsExactly("plugin-2.0.jar");
        assertThat(Files.readString(plugins().resolve("plugin-2.0.jar"))).isEqualTo("new");
    }

    @Test
    void replacesAFileUnderTheSameName() throws Exception {
        write.apply(upload(null, "a.jar", "old"));

        write.apply(upload("a.jar", "a.jar", "new"));

        assertThat(Files.readString(plugins().resolve("a.jar"))).isEqualTo("new");
    }

    @Test
    void refusesToReplaceAMissingFile() {
        assertThatThrownBy(() -> write.apply(upload("nope.jar", "a.jar", "x")))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesNamesThatLeaveTheFolder() {
        for (String name : new String[] {"../config.json", "a/b.jar", ".hidden.jar", ""}) {
            assertThatThrownBy(() -> write.apply(upload(null, name, "x")))
                    .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        assertThat(fx.server.dataDir().resolve("config.json")).doesNotExist();
    }

    @Test
    void deletesAFile() {
        write.apply(upload(null, "a.jar", "x"));

        delete.apply(new Job<>(fx.server, "a.jar"));

        assertThat(list.apply(fx.server).files()).isEmpty();
        assertThatThrownBy(() -> delete.apply(new Job<>(fx.server, "a.jar")))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void refusesAFolderLinkedToTheBackendsOwnFiles() throws Exception {
        // What a plugin could do from inside the server's container
        Files.createSymbolicLink(plugins(), fx.server.home());
        Path compose = fx.server.home().resolve("docker-compose.yml");

        assertThatThrownBy(() -> write.apply(upload("docker-compose.yml", "docker-compose.yml", "evil")))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThatThrownBy(() -> delete.apply(new Job<>(fx.server, "docker-compose.yml")))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThatThrownBy(() -> list.apply(fx.server))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(Files.readString(compose)).isEqualTo("services: {}\n");
    }

    @Test
    void doesNotListLinksInTheFolder() throws Exception {
        Files.createDirectories(plugins());
        Files.createSymbolicLink(plugins().resolve("compose.jar"), fx.server.home().resolve("docker-compose.yml"));

        assertThat(list.apply(fx.server).files()).isEmpty();
    }
}
