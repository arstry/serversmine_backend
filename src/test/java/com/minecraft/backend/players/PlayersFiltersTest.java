package com.minecraft.backend.players;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.players.filters.ReadOnline;
import com.minecraft.backend.players.filters.ReadPlayerStats;
import com.minecraft.backend.players.filters.ReadPlayers;
import com.minecraft.backend.players.messages.OnlinePlayers;
import com.minecraft.backend.players.messages.Player;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.CommandRunner.CommandResult;
import com.minecraft.backend.shared.Fixtures;
import com.minecraft.backend.shared.Rcon;
import com.minecraft.backend.shared.filters.Compose;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.status.filters.ReadStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

class PlayersFiltersTest {

    static final String STEVE = "11111111-1111-1111-1111-111111111111";
    static final String ALEX = "22222222-2222-2222-2222-222222222222";
    static final String GRIEFER = "33333333-3333-3333-3333-333333333333";

    @TempDir
    Path root;

    private Fixtures fx;

    @BeforeEach
    void setUp() throws Exception {
        fx = new Fixtures(root).seeded();
        Path data = fx.server.dataDir();
        Files.writeString(data.resolve("server.properties"),
                "level-name=world\nenable-rcon=true\nrcon.port=25575\nrcon.password=secret\n");
        Files.writeString(data.resolve("usercache.json"), """
                [{"name":"Steve","uuid":"%s","expiresOn":"2027-01-12 20:30:53 +0000"},
                 {"name":"Alex","uuid":"%s","expiresOn":"2027-01-12 20:30:53 +0000"}]""".formatted(STEVE, ALEX));
        Files.writeString(data.resolve("ops.json"), """
                [{"uuid":"%s","name":"Steve","level":4,"bypassesPlayerLimit":false}]""".formatted(STEVE));
        Files.writeString(data.resolve("whitelist.json"), """
                [{"uuid":"%s","name":"Alex"}]""".formatted(ALEX));
        Files.writeString(data.resolve("banned-players.json"), """
                [{"uuid":"%s","name":"Griefer","created":"2026-12-01 10:00:00 +0000","source":"Steve",
                  "expires":"forever","reason":"Griefing"}]""".formatted(GRIEFER));
        Path stats = Files.createDirectories(data.resolve("world/players/stats"));
        Files.writeString(stats.resolve(STEVE + ".json"), """
                {"stats":{"minecraft:custom":{"minecraft:play_time":72000,"minecraft:deaths":3,
                  "minecraft:mob_kills":40,"minecraft:player_kills":1,"minecraft:walk_one_cm":100000,
                  "minecraft:sprint_one_cm":50000,"minecraft:jump":900},
                  "minecraft:mined":{"minecraft:stone":120,"minecraft:dirt":30},
                  "minecraft:crafted":{"minecraft:torch":64}},"DataVersion":4000}""");
        Files.writeString(Files.createDirectories(data.resolve("world/players/data")).resolve(STEVE + ".dat"), "nbt");
    }

    @Test
    void mergesWhoJoinedWithOpsWhitelistAndBans() {
        List<Player> players = new ReadPlayers(Fixtures.JSON).apply(fx.server);

        assertThat(players).extracting(Player::name).containsExactly("Alex", "Griefer", "Steve");
        Player steve = players.get(2);
        assertThat(steve.opLevel()).isEqualTo(4);
        assertThat(steve.lastSeen()).isNotNull();
        assertThat(steve.highlights().playTimeSeconds()).isEqualTo(3600);
        assertThat(steve.highlights().deaths()).isEqualTo(3);
        assertThat(steve.highlights().mobKills()).isEqualTo(40);
        assertThat(steve.highlights().playerKills()).isEqualTo(1);
        assertThat(steve.highlights().distanceCm()).isEqualTo(150000);
        assertThat(steve.highlights().blocksMined()).isEqualTo(150);
        assertThat(steve.highlights().itemsCrafted()).isEqualTo(64);
        Player alex = players.get(0);
        assertThat(alex.whitelisted()).isTrue();
        assertThat(alex.highlights()).isNull();
        assertThat(alex.lastSeen()).isNull();
        assertThat(players.get(1).ban().reason()).isEqualTo("Griefing");
        assertThat(players.get(1).ban().expires()).isEqualTo("forever");
    }

    @Test
    void knowsNobodyOnANewServer() throws Exception {
        Fixtures fresh = new Fixtures(Files.createDirectories(root.resolve("fresh"))).seeded();
        assertThat(new ReadPlayers(Fixtures.JSON).apply(fresh.server)).isEmpty();
    }

    @Test
    void listsAllStatisticsOfAPlayer() {
        var stats = new ReadPlayerStats(Fixtures.JSON).apply(new Job<>(fx.server, STEVE));

        assertThat(stats).containsOnlyKeys("minecraft:crafted", "minecraft:custom", "minecraft:mined");
        assertThat(stats.get("minecraft:mined")).containsExactly(
                org.assertj.core.api.Assertions.entry("minecraft:stone", 120L),
                org.assertj.core.api.Assertions.entry("minecraft:dirt", 30L));
        assertThatThrownBy(() -> new ReadPlayerStats(Fixtures.JSON).apply(new Job<>(fx.server, ALEX)))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThatThrownBy(() -> new ReadPlayerStats(Fixtures.JSON).apply(new Job<>(fx.server, "../../config")))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private ReadOnline online(String state, Rcon rcon) {
        var runner = new Fixtures.FakeRunner(command -> new CommandResult(0, "{\"State\":\"" + state + "\"}", ""));
        return new ReadOnline(new ReadStatus(new Compose(fx.readConfig(), runner), Fixtures.JSON), rcon);
    }

    @Test
    void asksTheRunningServerWhoIsOnline() {
        List<String> calls = new ArrayList<>();
        OnlinePlayers result = online("running", (host, port, password, command) -> {
            calls.add(host + ":" + port + " " + password + " " + command);
            return "There are 2 of a max of 20 players online: Steve, §aAlex";
        }).apply(fx.server);

        assertThat(calls).containsExactly("paper:25575 secret list");
        assertThat(result).isEqualTo(new OnlinePlayers(true, 2, 20, List.of("Steve", "Alex")));
    }

    @Test
    void readsAnEmptyServer() {
        OnlinePlayers result = online("running", (h, p, pw, c) -> "There are 0 of a max of 20 players online: ")
                .apply(fx.server);

        assertThat(result).isEqualTo(new OnlinePlayers(true, 0, 20, List.of()));
    }

    @Test
    void doesNotAskAStoppedServer() {
        OnlinePlayers result = online("exited", (h, p, pw, c) -> {
            throw new AssertionError("asked a stopped server");
        }).apply(fx.server);

        assertThat(result).isEqualTo(OnlinePlayers.STOPPED);
    }

    @Test
    void refusesWhenRconIsOff() throws Exception {
        Files.writeString(fx.server.dataDir().resolve("server.properties"), "enable-rcon=false\n");

        assertThatThrownBy(() -> online("running", (h, p, pw, c) -> "").apply(fx.server))
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void refusesALevelNameOutsideTheVolume() throws Exception {
        Files.writeString(fx.server.dataDir().resolve("server.properties"), "level-name=../../home\n");

        assertThatThrownBy(() -> new ReadPlayers(Fixtures.JSON).apply(fx.server))
                .isInstanceOf(ApiException.class);
    }
}
