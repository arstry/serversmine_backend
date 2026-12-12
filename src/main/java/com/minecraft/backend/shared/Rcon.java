package com.minecraft.backend.shared;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Runs a command on a server through RCON and returns what it answers. */
public interface Rcon {

    String command(String host, int port, String password, String command);

    /**
     * The Source RCON protocol the servers speak: log in, send one command, read
     * one answer, close. Packets are little-endian: length, id, type, body, two NULs.
     */
    @Component
    class Client implements Rcon {
        private static final int TIMEOUT_MILLIS = 3_000;
        private static final int LOGIN = 3;
        private static final int COMMAND = 2;

        @Override
        public String command(String host, int port, String password, String command) {
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new InetSocketAddress(host, port), TIMEOUT_MILLIS);
                socket.setSoTimeout(TIMEOUT_MILLIS);
                OutputStream out = socket.getOutputStream();
                DataInputStream in = new DataInputStream(socket.getInputStream());

                out.write(packet(1, LOGIN, password));
                if (read(in).id() == -1) {
                    throw ApiException.failed("RCON refused the password of " + host);
                }
                out.write(packet(2, COMMAND, command));
                return read(in).body();
            } catch (IOException e) {
                throw ApiException.failed("Cannot reach RCON at " + host + ":" + port + ": " + e.getMessage());
            }
        }

        private static byte[] packet(int id, int type, String body) {
            byte[] text = body.getBytes(StandardCharsets.UTF_8);
            ByteBuffer buffer = ByteBuffer.allocate(14 + text.length).order(ByteOrder.LITTLE_ENDIAN);
            buffer.putInt(10 + text.length).putInt(id).putInt(type).put(text).put((byte) 0).put((byte) 0);
            return buffer.array();
        }

        private static Packet read(DataInputStream in) throws IOException {
            int length = Integer.reverseBytes(in.readInt());
            if (length < 10 || length > 1 << 20) {
                throw new IOException("bad RCON packet length " + length);
            }
            byte[] data = in.readNBytes(length);
            ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            int id = buffer.getInt();
            buffer.getInt();
            return new Packet(id, new String(data, 8, length - 10, StandardCharsets.UTF_8));
        }

        private record Packet(int id, String body) {
        }
    }
}
