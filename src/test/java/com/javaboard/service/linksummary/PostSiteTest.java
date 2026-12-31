package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Which links are to somebody's post, and whose. X's answer has the shape X documents for its oEmbed. */
class PostSiteTest {

    private final PostSite x = new XPosts();
    private final PostSite threads = new ThreadsPosts();
    private final List<URI> asked = new ArrayList<>();

    private Optional<String> x(String address, String answer) {
        return x.author(URI.create(address), question -> {
            asked.add(question);
            return Optional.ofNullable(answer);
        });
    }

    private Optional<String> threads(String address) {
        return threads.author(URI.create(address), question -> {
            throw new AssertionError("asked " + question);
        });
    }

    @Test
    void onlyTheirOwnHosts() {
        assertThat(List.of("x.com", "www.x.com", "twitter.com", "mobile.twitter.com", "X.com")).allMatch(x::has);
        assertThat(List.of("netflix.com", "x.com.example.com", "notx.com", "publish.x.com")).noneMatch(x::has);
        assertThat(List.of("threads.com", "www.threads.net", "WWW.threads.com")).allMatch(threads::has);
        assertThat(List.of("mythreads.com", "threads.com.example.com", "threads.org")).noneMatch(threads::has);
    }

    @Test
    void theNameXGivesOrElseTheAccountInTheAddress() {
        var answer = "{\"url\":\"https://x.com/a/status/20\",\"author_name\":\" 홍길동 \",\"html\":\"<blockquote></blockquote>\"}";
        Map.of("https://x.com/some_one/status/20", "some_one", "https://twitter.com/some_one/status/20/photo/1", "some_one",
                "https://x.com/i/web/status/20", "i", "https://x.com/i/status/20?lang=ko", "i").forEach((post, account) -> {
            asked.clear();
            assertThat(x(post, answer)).as(post).contains("X, 홍길동");
            assertThat(asked).containsExactly(URI.create(
                    "https://publish.x.com/oembed?omit_script=1&dnt=1&url=https%3A%2F%2Fx.com%2F" + account + "%2Fstatus%2F20"));
        });
        for (var other : new String[]{null, "", "{}", "[]", "<html>", "{\"author_name\":\"\"}"}) {
            assertThat(x("https://x.com/some_one/status/20", other)).as(other).contains("X, @some_one");
            assertThat(x("https://x.com/i/status/20", other)).as(other).isEmpty();
        }
    }

    @Test
    void theAccountInAThreadsAddress() {
        assertThat(threads("https://www.threads.com/@hong.gil_dong/post/DAbc-1_x")).contains("스레드, @hong.gil_dong");
        assertThat(threads("https://threads.net/@hong/post/DAbc?xmt=1")).contains("스레드, @hong");
    }

    @Test
    void aLinkThatIsNotToAPostSaysNothing() {
        for (var other : new String[]{"https://x.com/some_one", "https://x.com", "https://x.com/search?q=a", "https://x.com/a/status/abc"}) {
            assertThat(x(other, "{}")).as(other).isEmpty();
        }
        assertThat(asked).isEmpty();
        for (var other : new String[]{"https://www.threads.com/@hong", "https://www.threads.com/t/DAbc", "https://www.threads.com"}) {
            assertThat(threads(other)).as(other).isEmpty();
        }
    }
}
