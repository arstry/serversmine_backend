package com.example.backend.filters;

import com.example.backend.messages.Job;
import com.example.backend.messages.Request;
import com.example.backend.messages.Server;
import com.example.backend.pipeline.Filter;
import com.example.backend.settings.MinecraftSettings;
import com.example.backend.support.ApiException;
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
