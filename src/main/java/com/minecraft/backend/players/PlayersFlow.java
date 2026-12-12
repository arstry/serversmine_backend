package com.minecraft.backend.players;

import com.minecraft.backend.pipeline.Pipeline;
import com.minecraft.backend.players.filters.ReadOnline;
import com.minecraft.backend.players.filters.ReadPlayerStats;
import com.minecraft.backend.players.filters.ReadPlayers;
import com.minecraft.backend.players.messages.OnlinePlayers;
import com.minecraft.backend.players.messages.Player;
import com.minecraft.backend.shared.filters.ResolveServer;
import com.minecraft.backend.shared.messages.Request;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/servers/{name}/players: resolve → everyone the server's files know.
 * GET .../players/online: resolve → who is in now, over RCON.
 * GET .../players/{uuid}/stats: resolve → all of one player's statistics.
 */
@RestController
@RequestMapping("/api/servers")
public class PlayersFlow {

    private final Pipeline<String, List<Player>> players;
    private final Pipeline<String, OnlinePlayers> online;
    private final Pipeline<Request<String>, Map<String, Map<String, Long>>> stats;

    public PlayersFlow(ResolveServer resolve, ReadPlayers readPlayers, ReadOnline readOnline,
            ReadPlayerStats readPlayerStats) {
        this.players = Pipeline.from(resolve).then(readPlayers);
        this.online = Pipeline.from(resolve).then(readOnline);
        this.stats = Pipeline.from(resolve.<String>keeping()).then(readPlayerStats);
    }

    @GetMapping("/{name}/players")
    public List<Player> players(@PathVariable String name) {
        return players.run(name);
    }

    @GetMapping("/{name}/players/online")
    public OnlinePlayers online(@PathVariable String name) {
        return online.run(name);
    }

    @GetMapping("/{name}/players/{uuid}/stats")
    public Map<String, Map<String, Long>> stats(@PathVariable String name, @PathVariable String uuid) {
        return stats.run(new Request<>(name, uuid));
    }
}
