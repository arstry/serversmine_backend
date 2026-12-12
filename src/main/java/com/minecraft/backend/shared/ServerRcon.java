package com.minecraft.backend.shared;

import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.shared.messages.Server;
import java.util.Map;

/**
 * A console command for a running server, over RCON: the backend reaches the
 * server's container by its name in the shared Docker network, with the port
 * and password of its server.properties.
 */
public final class ServerRcon {

    private ServerRcon() {
    }

    public static String command(Rcon rcon, Server server, String command) {
        Map<String, String> properties = ReadProperties.parse(
                ReadProperties.lines(server.dataDir().resolve("server.properties")));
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
        return rcon.command(server.name(), port, password, command);
    }
}
