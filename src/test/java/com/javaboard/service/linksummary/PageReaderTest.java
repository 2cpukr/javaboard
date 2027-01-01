package com.javaboard.service.linksummary;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Which addresses the server opens to summarise a link, and what it takes from there. */
class PageReaderTest {

    private final List<String> asked = new CopyOnWriteArrayList<>();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        page("/page", "text/html; charset=utf-8", "<p>본문</p>".getBytes(StandardCharsets.UTF_8));
        page("/euc", "text/html", "<meta charset=\"euc-kr\"><p>똠방각하</p>".getBytes(Charset.forName("MS949")));
        page("/post", "application/json; charset=utf-8", "{\"html\":\"글\"}".getBytes(StandardCharsets.UTF_8));
        page("/file", "application/pdf", new byte[10]);
        page("/big", "text/html", new byte[PageReader.MAX_BYTES + 1]);
        leads("/moved", "/page");
        leads("/loop", "/loop");
        leads("/inside", "http://169.254.169.254/latest/meta-data");
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void page(String path, String type, byte[] body) {
        server.createContext(path, exchange -> {
            asked.add(path);
            exchange.getResponseHeaders().add("Content-Type", type);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private void leads(String path, String to) {
        server.createContext(path, exchange -> {
            asked.add(path);
            exchange.getResponseHeaders().add("Location", to);
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
    }

    private URI at(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    /** Lets the test's own server through and nothing else. */
    private final PageReader reader = new PageReader(address -> address.getHost().equals("127.0.0.1"));

    @Test
    void onlyWebAddressesByNameAreOpened() {
        assertThat(PageReader.checked("https://news.example.com/a?b=1#c")).contains(URI.create("https://news.example.com/a?b=1"));
        assertThat(PageReader.checked("http://ko.example.org/위키")).isPresent();
        for (var refused : new String[]{"http://127.0.0.1/", "http://[::1]/", "http://localhost/", "http://db/", "http://2130706433/",
                "http://a.localhost/", "https://news.example.com:8443/", "http://news.example.com:443/", "https://u:p@news.example.com/",
                "ftp://news.example.com/", "file:///etc/passwd", "https://", "https://news.example.com/ a",
                "https://news.example.com/" + "a".repeat(2000), null}) {
            assertThat(PageReader.checked(refused)).as(String.valueOf(refused)).isEmpty();
        }
    }

    @Test
    void whoSharedItDoesNotMakeAnotherAddress() {
        for (var shared : new String[]{"?id=3&utm_source=kakao&utm_medium=x", "?utm_source=kakao&id=3", "?id=3&fbclid=abc", "?id=3"}) {
            assertThat(PageReader.checked("https://news.example.com/a" + shared)).as(shared)
                    .contains(URI.create("https://news.example.com/a?id=3"));
        }
        assertThat(PageReader.checked("https://news.example.com/a?gclid=1")).contains(URI.create("https://news.example.com/a"));
    }

    @Test
    void theServersOwnNetworkIsNeverOpened() {
        assertThat(new PageReader().read(at("/page"), host -> false)).isEmpty();
        assertThat(new PageReader().read(URI.create("http://localhost.localdomain/"), host -> false)).isEmpty();
        assertThat(asked).isEmpty();
        assertThat(reader.read(at("/inside"), host -> false)).isEmpty();
        assertThat(asked).containsExactly("/inside");
    }

    @Test
    void pagesAreReadInTheirOwnLetters() {
        assertThat(reader.read(at("/moved"), host -> false)).contains("<p>본문</p>");
        assertThat(reader.read(at("/euc"), host -> false).orElseThrow()).contains("똠방각하");
    }

    @Test
    void jsonIsReadOnlyWhereItIsAskedFor() {
        assertThat(reader.readJson(at("/post"), host -> false)).contains("{\"html\":\"글\"}");
        assertThat(reader.readJson(at("/page"), host -> false)).isEmpty();
        assertThat(reader.read(at("/post"), host -> false)).isEmpty();
    }

    @Test
    void anythingElseIsNotRead() {
        for (var path : new String[]{"/file", "/big", "/loop"}) {
            assertThat(reader.read(at(path), host -> false)).as(path).isEmpty();
        }
        assertThat(asked).filteredOn("/loop"::equals).hasSize(PageReader.MAX_HOPS + 1);
        assertThat(reader.read(at("/page"), "127.0.0.1"::equals)).isEmpty();
    }

    @Test
    void aSiteThatDoesNotGiveThePageIsTold() {
        server.createContext("/closed", exchange -> {
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
        });
        server.createContext("/cut", HttpExchange::close);
        leads("/to-closed", "/closed");
        for (var page : Map.of("/closed", 403, "/to-closed", 403, "/none", 404, "/cut", 0).entrySet()) {
            assertThatThrownBy(() -> reader.read(at(page.getKey()), host -> false)).as(page.getKey())
                    .isInstanceOfSatisfying(PageReader.Withheld.class, withheld -> assertThat(withheld.status()).isEqualTo(page.getValue()));
            assertThat(reader.readJson(at(page.getKey()), host -> false)).as(page.getKey()).isEmpty();
        }
    }

    @Test
    void aSiteThatIsDownIsToldFromAPageThatIsNotThere() {
        for (var status : new int[]{500, 503, 429}) {
            server.createContext("/busy" + status, exchange -> {
                exchange.sendResponseHeaders(status, -1);
                exchange.close();
            });
            assertThatThrownBy(() -> reader.read(at("/busy" + status), host -> false)).isInstanceOf(PageReader.NoAnswer.class);
        }
        var page = at("/page");
        server.stop(0);
        assertThatThrownBy(() -> reader.read(page, host -> false)).isInstanceOf(PageReader.NoAnswer.class);
    }
}
