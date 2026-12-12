package com.minecraft.backend.players.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.players.messages.OnlinePlayers;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.Rcon;
import com.minecraft.backend.shared.ServerRcon;
import com.minecraft.backend.shared.messages.Server;
import com.minecraft.backend.status.filters.ReadStatus;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Server → who is online, asking the running server ("list") over RCON. */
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
        String answer = FORMATTING.matcher(ServerRcon.command(rcon, server, "list")).replaceAll("");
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
