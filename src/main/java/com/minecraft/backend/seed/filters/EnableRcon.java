package com.minecraft.backend.seed.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.properties.filters.ApplyPropertyChanges;
import com.minecraft.backend.properties.filters.ReadProperties;
import com.minecraft.backend.properties.filters.SaveProperties;
import com.minecraft.backend.properties.messages.PropertiesChange;
import com.minecraft.backend.properties.messages.PropertiesFile;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Server;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Turns RCON on in the data volume's server.properties, so the backend can ask
 * a running server who is online. Keeps the password once there is one; makes
 * a random one otherwise. RCON stays inside the Docker network: its port is
 * never published. Commands are not echoed to the ops in game.
 */
@Component
public class EnableRcon implements Filter<Server, Server> {

    private final ApplyPropertyChanges apply;
    private final SaveProperties save;
    private final SecureRandom random = new SecureRandom();

    public EnableRcon(ApplyPropertyChanges apply, SaveProperties save) {
        this.apply = apply;
        this.save = save;
    }

    @Override
    public Server apply(Server server) {
        var file = PropertiesFile.SERVER;
        var lines = ReadProperties.lines(server.dataDir().resolve(file.fileName()));
        Map<String, String> current = ReadProperties.parse(lines);

        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("enable-rcon", "true");
        wanted.put("broadcast-rcon-to-ops", "false");
        if (current.getOrDefault("rcon.password", "").isBlank()) {
            byte[] secret = new byte[18];
            random.nextBytes(secret);
            wanted.put("rcon.password", HexFormat.of().formatHex(secret));
        }
        if (current.getOrDefault("rcon.port", "").isBlank()) {
            wanted.put("rcon.port", "25575");
        }
        wanted.entrySet().removeIf(entry -> entry.getValue().equals(current.get(entry.getKey())));
        if (!wanted.isEmpty()) {
            save.apply(apply.apply(new Job<>(server, new PropertiesChange(file, wanted, lines))));
        }
        return server;
    }
}
