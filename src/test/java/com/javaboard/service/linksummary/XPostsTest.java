package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Which links are posts on X, and what is taken from X's answer. The answer has the shape X documents for its oEmbed. */
class XPostsTest {

    private final XPosts x = new XPosts();

    private static String answer(String author, String said) {
        return """
                {"url":"https://x.com/a/status/20","author_name":"%s","provider_name":"X","type":"rich",
                 "html":"<blockquote class=\\"twitter-tweet\\" data-dnt=\\"true\\"><p lang=\\"ko\\" dir=\\"ltr\\">%s<\\/p>&mdash; %s (@a) <a href=\\"https://x.com/a/status/20\\">December 31, 2026<\\/a><\\/blockquote>"}"""
                .formatted(author, said, author);
    }

    @Test
    void onlyItsOwnHosts() {
        assertThat(new String[]{"x.com", "www.x.com", "twitter.com", "mobile.twitter.com", "X.com"}).allMatch(x::has);
        assertThat(new String[]{"netflix.com", "x.com.example.com", "notx.com", "publish.x.com"}).noneMatch(x::has);
    }

    @Test
    void aPostIsAskedForUnderItsOwnAddress() {
        Map.of("https://x.com/some_one/status/20", "some_one", "https://twitter.com/some_one/status/20/photo/1", "some_one",
                "https://x.com/i/web/status/20", "i", "https://x.com/i/status/20?lang=ko", "i").forEach((post, user) ->
                assertThat(x.question(URI.create(post))).as(post).contains(URI.create(
                        "https://publish.x.com/oembed?omit_script=1&dnt=1&url=https%3A%2F%2Fx.com%2F" + user + "%2Fstatus%2F20")));
        for (var other : new String[]{"https://x.com/some_one", "https://x.com", "https://x.com/search?q=a", "https://x.com/a/status/abc"}) {
            assertThat(x.question(URI.create(other))).as(other).isEmpty();
        }
    }

    @Test
    void theWordsAndTheAuthorAreTaken() {
        var page = x.page(answer("홍길동", "서버 메모리 값이 &lt;또&gt; 올랐습니다.<br>내년에도 <a href='https://x.com/hashtag/a'>#오른답니다</a> "
                + "<a href='https://t.co/abc'>https://t.co/abc</a> <a href='https://t.co/def'>pic.twitter.com/def</a>")).orElseThrow();
        assertThat(page.text().text()).isEqualTo("서버 메모리 값이 <또> 올랐습니다. 내년에도 #오른답니다");
        assertThat(page.source()).isEqualTo("X, 홍길동");
        assertThat(page.more()).isEmpty();
        assertThat(x.page(answer("", "서버 메모리 값이 또 올랐습니다."))).get().extracting(LinkPage::source).isEqualTo("X");
    }

    @Test
    void aPictureOrAnotherAnswerIsNothingToSummarise() {
        assertThat(x.page(answer("홍길동", "<a href='https://t.co/def'>pic.twitter.com/def</a>"))).isEmpty();
        for (var other : new String[]{"", "{}", "[]", "<html>", "{\"html\":5}"}) {
            assertThat(x.page(other)).as(other).isEmpty();
        }
    }
}
