package com.minecraft.backend.shared.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.MinecraftSettings;
import com.minecraft.backend.shared.messages.Job;
import com.minecraft.backend.shared.messages.Request;
import com.minecraft.backend.shared.messages.Server;
import org.springframework.stereotype.Component;

/** Server name → where its files are. Only servers listed in the settings pass. */
@Component
public class ResolveServer implements Filter<String, Server> {

    private final MinecraftSettings settings;

    public ResolveServer(MinecraftSettings settings) {
        this.settings = settings;
    }

    @Override
    public Server apply(String name) {
        if (name == null || !settings.servers().containsKey(name)) {
            throw ApiException.notFound("No server " + name + ": use one of " + settings.servers().keySet());
        }
        return new Server(
                name,
                settings.home().resolve(name),
                settings.configDir().resolve(name + ".json"),
                settings.dataDir().resolve(name));
    }

    /** The same filter for a request, keeping its payload. */
    public <T> Filter<Request<T>, Job<T>> keeping() {
        return request -> new Job<>(apply(request.server()), request.payload());
    }
}
