package com.javaboard.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A name server on 127.0.0.1 for tests of what the site asks the DNS: {@code mx.test} has a mail server,
 * {@code address.test} and {@code address6.test} only an address, {@code nomail.test} says it takes no mail,
 * {@code nothing.test} exists with neither, {@code broken.test} is answered with a server failure, {@code silent.test}
 * not at all, and any other name does not exist. Remembers what it was asked ("mx.test MX").
 */
public final class FakeDns implements AutoCloseable {

    private static final Map<Integer, String> TYPES = Map.of(1, "A", 15, "MX", 28, "AAAA");
    private static final int SERVER_FAILURE = 2;
    private static final int NO_SUCH_NAME = 3;

    private final DatagramSocket socket;
    private final List<String> asked = new CopyOnWriteArrayList<>();

    public FakeDns() {
        try {
            socket = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        } catch (SocketException e) {
            throw new IllegalStateException(e);
        }
        Thread.ofPlatform().daemon().name("fake-dns").start(this::serve);
    }

    public String url() {
        return "dns://127.0.0.1:" + socket.getLocalPort();
    }

    public List<String> asked() {
        return asked;
    }

    @Override
    public void close() {
        socket.close();
    }

    private void serve() {
        while (!socket.isClosed()) {
            try {
                var packet = new DatagramPacket(new byte[512], 512);
                socket.receive(packet);
                var reply = answer(packet.getData());
                if (reply != null) {
                    socket.send(new DatagramPacket(reply, reply.length, packet.getSocketAddress()));
                }
            } catch (IOException e) {
                // Closed, or one lost answer: the site then waits as for a silent server.
            }
        }
    }

    private byte[] answer(byte[] query) {
        var name = new StringBuilder();
        int at = 12;
        while (query[at] != 0) {
            name.append(name.isEmpty() ? "" : ".").append(new String(query, at + 1, query[at], StandardCharsets.US_ASCII));
            at += query[at] + 1;
        }
        var type = TYPES.getOrDefault((int) query[at + 2], "?");
        asked.add(name + " " + type);
        int end = at + 5;
        return switch (name + " " + type) {
            // Preference 10, host "mail" under the asked name (a pointer to it); preference 0, host "." (RFC 7505).
            case "mx.test MX" -> reply(query, end, 0, new byte[]{0, 10, 4, 'm', 'a', 'i', 'l', (byte) 0xC0, 12});
            case "nomail.test MX" -> reply(query, end, 0, new byte[]{0, 0, 0});
            case "address.test A" -> reply(query, end, 0, new byte[]{127, 0, 0, 1});
            case "address6.test AAAA" -> reply(query, end, 0, new byte[16]);
            case "address.test MX", "address6.test MX", "address6.test A", "nothing.test MX", "nothing.test A", "nothing.test AAAA" ->
                    reply(query, end, 0, null);
            case "broken.test MX" -> reply(query, end, SERVER_FAILURE, null);
            case "silent.test MX" -> null;
            default -> reply(query, end, NO_SUCH_NAME, null);
        };
    }

    /** The query's id and question, the result code and, when given, one record of the asked type. */
    private static byte[] reply(byte[] query, int end, int code, byte[] data) {
        var out = new ByteArrayOutputStream();
        out.write(query, 0, 2);
        out.writeBytes(new byte[]{(byte) 0x81, (byte) (0x80 | code), 0, 1, 0, (byte) (data == null ? 0 : 1), 0, 0, 0, 0});
        out.write(query, 12, end - 12);
        if (data != null) {
            out.writeBytes(new byte[]{(byte) 0xC0, 12, 0, query[end - 3], 0, 1, 0, 0, 0, 60, 0, (byte) data.length});
            out.writeBytes(data);
        }
        return out.toByteArray();
    }
}
