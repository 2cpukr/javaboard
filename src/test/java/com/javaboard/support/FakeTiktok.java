package com.javaboard.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stands in for TikTok's short addresses ({@code javaboard.video.tiktok-site}): answers with where each one leads. */
public final class FakeTiktok implements AutoCloseable {

    public static final String VIDEO = "7234567890123456789";

    public final List<String> asked = new CopyOnWriteArrayList<>();
    private final HttpServer server;

    public FakeTiktok() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            asked.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            var leads = switch (exchange.getRequestURI().getPath()) {
                case "/ZSvideo1/" -> "https://www.tiktok.com/@/video/" + VIDEO + "?_r=1&u_code=who-shared-it&" + "x=".repeat(200);
                case "/ZSnamed1/" -> "https://www.tiktok.com/@some.user/video/" + VIDEO + "?_r=1";
                case "/ZSagain1/" -> "https://www.tiktok.com/t/ZTvideo1/";
                case "/t/ZTvideo1/" -> "https://m.tiktok.com/@some.user/video/" + VIDEO;
                case "/ZSloop11/" -> "https://vt.tiktok.com/ZSloop11/";
                case "/ZSgone11/" -> "https://www.tiktok.com/?_r=1";
                case "/ZSphoto1/" -> "https://www.tiktok.com/@some.user/photo/" + VIDEO;
                case "/ZSaway11/" -> "http://127.0.0.1:" + address().getPort() + "/inside";
                default -> null;
            };
            if (leads != null) {
                exchange.getResponseHeaders().add("Location", leads);
            }
            exchange.sendResponseHeaders(leads != null ? 301 : exchange.getRequestURI().getPath().contains("busy") ? 503 : 200, -1);
            exchange.close();
        });
        server.start();
    }

    private InetSocketAddress address() {
        return server.getAddress();
    }

    public String site() {
        return "http://127.0.0.1:" + address().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
