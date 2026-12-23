package com.javaboard.service.collection.theme;

import com.javaboard.exception.BusinessException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Colours of a theme from tweakcn.com (a stand-in here) or from pasted code: colours only, readable, from that site only. */
class ThemeImportTest {

    private static final String THEME = """
            {"name":"violet","cssVars":{"theme":{"radius":"1rem"},
             "light":{"background":"oklch(0.98 0.01 300)","card":"#ffffff","foreground":"#2b2140","primary":"#6b3fd4",
                      "primary-foreground":"#ffffff","border":"#ddd3f0"},
             "dark":{"background":"#15181f","card":"#1e232d","foreground":"#e5e8ee","primary":"#8ab4ff",
                     "primary-foreground":"#10151f","border":"#323947"}}}""";

    private final List<String> asked = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private ThemeImport themes;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            var path = exchange.getRequestURI().getPath();
            asked.add(path);
            byte[] body = switch (path) {
                case "/r/themes/violet" -> THEME.getBytes(StandardCharsets.UTF_8);
                case "/r/themes/large" -> ("{\"x\":\"" + "a".repeat(ThemeImport.MAX_BYTES) + "\"}").getBytes(StandardCharsets.UTF_8);
                case "/r/themes/page" -> "<html>".getBytes(StandardCharsets.UTF_8);
                default -> new byte[0];
            };
            if ("/r/themes/away".equals(path)) {
                exchange.getResponseHeaders().add("Location", "/r/themes/violet");
                exchange.sendResponseHeaders(302, -1);
            } else {
                exchange.sendResponseHeaders(body.length == 0 ? 404 : 200, body.length == 0 ? -1 : body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        themes = new ThemeImport("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://tweakcn.com/themes/violet", " https://tweakcn.com/r/themes/violet.json ",
            "https://www.tweakcn.com/themes/violet?p=dashboard"})
    void aThemeAddressGivesItsLightAndDarkColours(String address) {
        var choices = themes.fromAddress(address).choices();

        assertThat(choices).extracting(ImportedTheme.Choice::label).containsExactly("밝은 색", "어두운 색");
        assertThat(choices.getFirst().found().code()).endsWith("-ffffff-2b2140-6b3fd4-ffffff-ddd3f0");
        assertThat(choices.get(1).found().code()).isEqualTo("15181f-1e232d-e5e8ee-8ab4ff-10151f-323947");
        assertThat(choices).noneMatch(ImportedTheme.Choice::changed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "http://tweakcn.com/themes/violet", "https://tweakcn.com.evil.example/themes/violet",
            "https://evil.example/https://tweakcn.com/themes/violet", "https://tweakcn.com@127.0.0.1/themes/violet",
            "https://tweakcn.com/themes/../admin", "https://127.0.0.1/themes/violet", "https://tweakcn.com/themes/a/b"})
    void noOtherAddressIsEverAsked(String address) {
        assertThatThrownBy(() -> themes.fromAddress(address)).isInstanceOf(BusinessException.class)
                .hasMessage(ThemeImport.OTHER_SITE);
        assertThat(asked).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "large", "page", "away"})
    void anAnswerWithoutColoursIsSaidPlainly(String id) {
        assertThatThrownBy(() -> themes.fromAddress("https://tweakcn.com/themes/" + id)).isInstanceOf(BusinessException.class)
                .hasMessage(ThemeImport.NO_ANSWER);
        assertThat(asked).as("a redirect is not followed").doesNotContain("/r/themes/violet");
    }

    @Test
    void pastedCodeOfDaisyUiAndShadcnGivesItsColours() {
        var daisy = themes.fromCode("""
                @plugin "daisyui/theme" {
                  name: "mine"; --color-base-100: #ffffff; --color-base-200: #f3effb; --color-base-content: #222222;
                  --color-primary: #336699; --color-primary-content: #ffffff; --radius-box: 1rem; }""").choices();
        assertThat(daisy).singleElement().satisfies(choice ->
                assertThat(choice.found().code()).contains("222222-336699-ffffff"));

        var shadcn = themes.fromCode("""
                :root { --background: 0 0% 100%; --foreground: 240 10% 4%; --primary: 240 6% 10%; --primary-foreground: 0 0% 98%; --border: 240 6% 90%; }
                .dark { --background: 240 10% 4%; --foreground: 0 0% 98%; --primary: 0 0% 98%; --primary-foreground: 240 6% 10%; --border: 240 4% 16%; }""").choices();
        assertThat(shadcn).extracting(ImportedTheme.Choice::label).containsExactly("밝은 색", "어두운 색");
        for (var junk : new String[]{"", "hello", "--color-primary: url(https://evil.example/x)", "--primary: red}body{display:none"}) {
            assertThatThrownBy(() -> themes.fromCode(junk)).as(junk).isInstanceOf(BusinessException.class);
        }
        assertThatThrownBy(() -> themes.fromCode("a".repeat(ThemeImport.MAX_CODE + 1))).isInstanceOf(BusinessException.class);
    }

    @Test
    void textLostInItsBackgroundIsPutRightAndTheBackgroundStays() {
        var pale = CollectionPalette.of("fff3c4-fffbe8-efcb55-ffe27a-ffffff-f5e29a").orElseThrow();
        var fixed = pale.readable();

        assertThat(fixed.code()).startsWith("fff3c4-fffbe8-").contains("-ffe27a-").endsWith("-f5e29a").isNotEqualTo(pale.code());
        assertThat(CssColor.ofHex(fixed.text()).contrast(CssColor.ofHex("fff3c4"))).isGreaterThanOrEqualTo(7);
        assertThat(CssColor.ofHex(fixed.onPrimary()).contrast(CssColor.ofHex("ffe27a"))).isGreaterThanOrEqualTo(4.5);
        assertThat(fixed.readable()).as("already readable").isEqualTo(fixed);
    }

    @Test
    void onlySixColoursEverReachTheStylesheet() {
        for (var bad : new String[]{null, "", "ffffff", "fff3c4-fffbe8-efcb55-ffe27a-ffffff-f5e29a;}", "FFF3C4-fffbe8-efcb55-ffe27a-ffffff-zzzzzz"}) {
            assertThat(CollectionPalette.of(bad)).as(bad).isEmpty();
        }
    }
}
