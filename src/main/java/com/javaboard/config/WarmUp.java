package com.javaboard.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Opens the pages visitors open most (home, sign-in, a few boards and posts linked from them) right after the server
 * started, from this machine: the first use of a page loads its classes, templates and queries, which would otherwise
 * keep the first visitors waiting. It runs beside normal requests, once, and only helps: whatever fails is left alone.
 * The User-Agent says it is a robot ({@code VisitorAgent}), so no visitor, view or banner is counted. Off with
 * {@code javaboard.warm-up.enabled=false}, and where the port is not fixed (tests, runs without a web server).
 */
@Component
public class WarmUp {

    /** Also what the User-Agent statistics show for the site's own requests. */
    public static final String USER_AGENT = "javaboard-warm-up-bot";
    private static final int BOARDS = 3;
    private static final int POSTS_PER_BOARD = 6;
    private static final Pattern BOARD_LINK = Pattern.compile("href=\"(/boards/[^/\"?#]+)[\"?#]");
    private static final Pattern POST_LINK = Pattern.compile("href=\"(/boards/[^/\"?#]+/\\d+)[\"?#]");
    private static final Logger log = LoggerFactory.getLogger(WarmUp.class);

    private final boolean enabled;
    private final Environment environment;

    public WarmUp(@Value("${javaboard.warm-up.enabled:true}") boolean enabled, Environment environment) {
        this.enabled = enabled;
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled || environment.getProperty("server.port", Integer.class, 8080) <= 0) {
            return;
        }
        var site = URI.create("http://" + environment.getProperty("server.address", "127.0.0.1") + ":"
                + environment.getProperty("local.server.port", "8080"));
        Thread.ofPlatform().daemon().name("warm-up").start(() -> {
            long start = System.nanoTime();
            int opened = open(site);
            log.info("Warm-up opened {} pages in {} ms", opened, Duration.ofNanos(System.nanoTime() - start).toMillis());
        });
    }

    /** How many pages answered 200; stops at the first one that cannot be asked at all. */
    static int open(URI site) {
        int opened = 0;
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            var home = get(client, site, "/");
            var pages = new ArrayList<>(List.of("/login"));
            for (var board : links(BOARD_LINK, home.body(), BOARDS)) {
                var list = get(client, site, board);
                opened += list.statusCode() == 200 ? 1 : 0;
                pages.addAll(links(POST_LINK, list.body(), POSTS_PER_BOARD));
            }
            pages.add("/");
            opened += home.statusCode() == 200 ? 1 : 0;
            for (var page : pages) {
                opened += get(client, site, page).statusCode() == 200 ? 1 : 0;
            }
        } catch (IOException | IllegalArgumentException e) {
            log.info("Warm-up stopped: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return opened;
    }

    private static HttpResponse<String> get(HttpClient client, URI site, String path) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(site.resolve(path)).header("User-Agent", USER_AGENT)
                .header("Accept", "text/html").timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static List<String> links(Pattern link, String page, int limit) {
        return link.matcher(page).results().map(found -> found.group(1)).distinct().limit(limit).toList();
    }
}
