package net.livaddons.util;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Minimal Discord RPC client that talks to the local Discord app over its IPC pipe
 * (a named pipe on Windows, a unix socket elsewhere). No external libraries needed.
 * Not thread safe: use it from one thread only.
 */
public final class DiscordIpc implements Closeable {
    private static final Gson GSON = new Gson();
    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;

    private final Transport transport;

    private DiscordIpc(Transport transport) {
        this.transport = transport;
    }

    /** Connects and performs the handshake. Throws if Discord is not running or refuses the app id. */
    public static DiscordIpc connect(String clientId) throws IOException {
        IOException last = null;
        for (int i = 0; i < 10; i++) {
            Transport transport;
            try {
                transport = open(i);
            } catch (IOException e) {
                last = e;
                continue;
            }
            if (transport == null) continue;
            DiscordIpc ipc = new DiscordIpc(transport);
            try {
                JsonObject hello = new JsonObject();
                hello.addProperty("v", 1);
                hello.addProperty("client_id", clientId);
                ipc.write(OP_HANDSHAKE, hello);
                JsonObject ready = ipc.readReply();
                if (ready == null || !"READY".equals(str(ready, "evt"))) {
                    throw new IOException("Discord refused the handshake: " + ready);
                }
                return ipc;
            } catch (IOException e) {
                ipc.close();
                last = e;
            }
        }
        throw last != null ? last : new IOException("Discord is not running");
    }

    /** Sets (or with null, clears) the rich presence. */
    public void setActivity(JsonObject activity) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        if (activity != null) args.add("activity", activity);
        JsonObject payload = new JsonObject();
        payload.addProperty("cmd", "SET_ACTIVITY");
        payload.add("args", args);
        payload.addProperty("nonce", UUID.randomUUID().toString());
        write(OP_FRAME, payload);
        JsonObject reply = readReply();
        if (reply != null && "ERROR".equals(str(reply, "evt"))) {
            throw new IOException("Discord rejected the activity: " + reply.get("data"));
        }
    }

    @Override
    public void close() {
        try {
            transport.close();
        } catch (IOException ignored) {
        }
    }

    private void write(int op, JsonObject json) throws IOException {
        byte[] data = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op).putInt(data.length).put(data);
        transport.write(buf.array());
    }

    /** Reads frames until a reply arrives, answering pings on the way. */
    private JsonObject readReply() throws IOException {
        while (true) {
            ByteBuffer header = ByteBuffer.wrap(transport.read(8)).order(ByteOrder.LITTLE_ENDIAN);
            int op = header.getInt();
            int length = header.getInt();
            if (length < 0 || length > 1 << 20) throw new IOException("Bad Discord frame length " + length);
            String body = new String(transport.read(length), StandardCharsets.UTF_8);
            JsonObject json = body.isEmpty() ? new JsonObject() : GSON.fromJson(body, JsonObject.class);
            switch (op) {
                case OP_PING -> write(OP_PONG, json);
                case OP_CLOSE -> throw new IOException("Discord closed the connection: " + body);
                case OP_FRAME -> {
                    return json;
                }
                default -> {
                }
            }
        }
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private static Transport open(int index) throws IOException {
        String name = "discord-ipc-" + index;
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return new PipeTransport(new RandomAccessFile("\\\\.\\pipe\\" + name, "rw"));
        }
        for (Path dir : unixDirs()) {
            Path socket = dir.resolve(name);
            if (!Files.exists(socket)) continue;
            SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
            try {
                channel.connect(UnixDomainSocketAddress.of(socket));
                return new SocketTransport(channel);
            } catch (IOException e) {
                channel.close();
            }
        }
        return null;
    }

    private static List<Path> unixDirs() {
        List<Path> bases = new ArrayList<>();
        for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String value = System.getenv(env);
            if (value != null && !value.isBlank()) bases.add(Path.of(value));
        }
        bases.add(Path.of("/tmp"));
        List<Path> dirs = new ArrayList<>();
        for (Path base : bases) {
            dirs.add(base);
            dirs.add(base.resolve("app/com.discordapp.Discord"));
            dirs.add(base.resolve(".flatpak/com.discordapp.Discord/xdg-run"));
            dirs.add(base.resolve("snap.discord"));
            dirs.add(base.resolve(".flatpak/dev.vencord.Vesktop/xdg-run"));
        }
        return dirs;
    }

    private interface Transport extends Closeable {
        void write(byte[] data) throws IOException;

        byte[] read(int length) throws IOException;
    }

    private record PipeTransport(RandomAccessFile file) implements Transport {
        @Override
        public void write(byte[] data) throws IOException {
            file.write(data);
        }

        @Override
        public byte[] read(int length) throws IOException {
            byte[] data = new byte[length];
            file.readFully(data);
            return data;
        }

        @Override
        public void close() throws IOException {
            file.close();
        }
    }

    private record SocketTransport(SocketChannel channel) implements Transport {
        @Override
        public void write(byte[] data) throws IOException {
            ByteBuffer buf = ByteBuffer.wrap(data);
            while (buf.hasRemaining()) channel.write(buf);
        }

        @Override
        public byte[] read(int length) throws IOException {
            ByteBuffer buf = ByteBuffer.allocate(length);
            while (buf.hasRemaining()) {
                if (channel.read(buf) < 0) throw new EOFException("Discord closed the socket");
            }
            return buf.array();
        }

        @Override
        public void close() throws IOException {
            channel.close();
        }
    }
}
