package com.minecraft.backend.shared;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.stereotype.Component;

/** Types lines into a running container's console, as `docker attach` would. */
public interface DockerConsole {

    void send(String container, List<String> lines);

    /**
     * Attaches to the container's stdin through the Docker Engine API on its unix
     * socket (POST /containers/{name}/attach, upgraded to a raw stream), writes
     * the lines and detaches. The connection is the only state and lives for one call.
     */
    @Component
    class Socket implements DockerConsole {
        private static final long DETACH_WAIT_MILLIS = 2_000;

        private final MinecraftSettings settings;

        public Socket(MinecraftSettings settings) {
            this.settings = settings;
        }

        @Override
        public void send(String container, List<String> lines) {
            String request = "POST /containers/" + URLEncoder.encode(container, StandardCharsets.UTF_8)
                    + "/attach?stream=1&stdin=1 HTTP/1.1\r\n"
                    + "Host: docker\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Upgrade: tcp\r\n"
                    + "Content-Length: 0\r\n\r\n";
            try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(settings.dockerSocket()))) {
                write(channel, request);
                String status = readHeaders(channel);
                if (!status.contains(" 101 ") && !status.contains(" 200 ")) {
                    throw ApiException.failed("Docker refused to attach to " + container + ": " + status);
                }
                // The servers run with a tty: Enter is a carriage return
                for (String line : lines) {
                    write(channel, line + "\r");
                }
                channel.shutdownOutput();
                waitForDetach(channel);
            } catch (IOException e) {
                throw ApiException.failed("Cannot reach Docker at " + settings.dockerSocket() + ": " + e.getMessage());
            }
        }

        private static void write(SocketChannel channel, String text) throws IOException {
            ByteBuffer buffer = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
        }

        /** Reads the HTTP response headers and returns its status line. */
        private static String readHeaders(SocketChannel channel) throws IOException {
            ByteArrayOutputStream headers = new ByteArrayOutputStream();
            ByteBuffer one = ByteBuffer.allocate(1);
            while (!headers.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")) {
                one.clear();
                if (channel.read(one) < 0) {
                    break;
                }
                headers.write(one.get(0));
            }
            String text = headers.toString(StandardCharsets.ISO_8859_1);
            int end = text.indexOf("\r\n");
            return end < 0 ? text : text.substring(0, end);
        }

        /** Lets Docker forward the input before the connection closes. */
        private static void waitForDetach(SocketChannel channel) throws IOException {
            channel.configureBlocking(false);
            ByteBuffer sink = ByteBuffer.allocate(1024);
            long deadline = System.currentTimeMillis() + DETACH_WAIT_MILLIS;
            while (System.currentTimeMillis() < deadline) {
                sink.clear();
                if (channel.read(sink) < 0) {
                    return;
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
