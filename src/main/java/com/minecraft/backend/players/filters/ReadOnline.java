package com.minecraft.backend.players.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.players.messages.OnlinePlayers;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Rcon;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Server → who is online, asking the running server ("list") over RCON. The
 * backend reaches the server's container by its name in the shared Docker
 * network, with the port and password of its server.properties.
 */
@Component
public class ReadOnline implements Filter<Server, OnlinePlayers> {

    private static final Pattern LIST = Pattern.compile(
            "There are (\\d+) of a max of (\\d+) players online:(.*)", Pattern.DOTALL);
    private static final Pattern FORMATTING = Pattern.compile("§.");

    private final ReadStatus readStatus;
    private final Rcon rcon;

    public ReadOnline(ReadStatus readStatus, Rcon rcon) {
        this.readStatus = readStatus;
        this.rcon = rcon;
    }

    @Override
    public OnlinePlayers apply(Server server) {
        if (!readStatus.apply(server).running()) {
            return OnlinePlayers.STOPPED;
        }
        Map<String, String> properties = PlayerFiles.serverProperties(server);
        String password = properties.getOrDefault("rcon.password", "");
        if (!"true".equals(properties.get("enable-rcon")) || password.isBlank()) {
            throw ApiException.conflict("RCON is off for " + server.name()
                    + ": restart the backend to turn it on, then start the server");
        }
        int port;
        try {
            port = Integer.parseInt(properties.getOrDefault("rcon.port", "25575").trim());
        } catch (NumberFormatException e) {
            throw ApiException.conflict("Invalid rcon.port for " + server.name());
        }
        String answer = FORMATTING.matcher(rcon.command(server.name(), port, password, "list")).replaceAll("");
        Matcher match = LIST.matcher(answer.trim());
        if (!match.matches()) {
            throw ApiException.failed("Unexpected answer to list: " + answer);
        }
        List<String> names = Arrays.stream(match.group(3).split(","))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .toList();
        return new OnlinePlayers(true, Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)), names);
    }
}
