package com.minecraft.backend.shared;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Reads from the Docker Engine API, e.g. a container's resource usage. */
public interface DockerApi {

    /** GET on the API; the response body, or null when Docker answers 404. */
    String get(String path);

    /**
     * Plain HTTP/1.0 over the unix socket: Docker then answers without chunks and
     * closes the connection, so the body is everything after the headers.
     */
    @Component
    class Socket implements DockerApi {

        private final MinecraftSettings settings;

        public Socket(MinecraftSettings settings) {
            this.settings = settings;
        }

        @Override
        public String get(String path) {
            String request = "GET " + path + " HTTP/1.0\r\nHost: docker\r\n\r\n";
            try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(settings.dockerSocket()))) {
                ByteBuffer out = ByteBuffer.wrap(request.getBytes(StandardCharsets.US_ASCII));
                while (out.hasRemaining()) {
                    channel.write(out);
                }
                ByteArrayOutputStream response = new ByteArrayOutputStream();
                ByteBuffer in = ByteBuffer.allocate(16 * 1024);
                while (channel.read(in) >= 0) {
                    response.write(in.array(), 0, in.position());
                    in.clear();
                }
                String text = response.toString(StandardCharsets.UTF_8);
                int split = text.indexOf("\r\n\r\n");
                String status = text.substring(0, Math.max(0, text.indexOf("\r\n")));
                if (status.contains(" 404 ")) {
                    return null;
                }
                if (!status.contains(" 200 ") || split < 0) {
                    throw ApiException.failed("Docker answered " + path + " with " + status);
                }
                return text.substring(split + 4);
            } catch (IOException e) {
                throw ApiException.failed("Cannot reach Docker at " + settings.dockerSocket() + ": " + e.getMessage());
            }
        }
    }
}
