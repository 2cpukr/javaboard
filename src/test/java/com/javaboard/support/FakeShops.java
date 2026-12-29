package com.javaboard.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stands in for the shops' short affiliate addresses ({@code javaboard.links.shop-site}): answers with where each one leads. */
public final class FakeShops implements AutoCloseable {

    public static final String PRODUCT = "https://www.coupang.com/vp/products/76?itemId=1&vendorItemId=2";

    public final List<String> asked = new CopyOnWriteArrayList<>();
    private final HttpServer server;

    public FakeShops() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            asked.add(exchange.getRequestURI().toString());
            var leads = switch (exchange.getRequestURI().getPath()) {
                case "/a/product" -> PRODUCT + "&src=1139000&lptag=AF123&traceid=V0-1";
                case "/e/_again" -> "https://s.click.aliexpress.com/s/last?aff_fcid=1";
                case "/s/last" -> "https://ko.aliexpress.com/item/100.html?spm=a2g&aff_fcid=1";
                case "/disk" -> "https://www.amazon.com/dp/B0ABC?tag=me-20";
                case "/a/loop" -> "/a/loop";
                case "/a/away" -> "https://evil.example.com/vp/products/76";
                case "/a/like" -> "https://coupang.com.example.com/vp/products/76";
                case "/a/inside" -> "http://169.254.169.254/latest";
                case "/a/markup" -> "https://www.coupang.com/vp/products/\"><script>";
                default -> null;
            };
            if (leads != null) {
                exchange.getResponseHeaders().add("Location", leads);
            }
            exchange.sendResponseHeaders(leads != null ? 302 : 403, -1);
            exchange.close();
        });
        server.start();
    }

    public String site() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
