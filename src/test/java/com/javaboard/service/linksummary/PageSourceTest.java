package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** Which paper or site a page says it is from. */
class PageSourceTest {

    private static String meta(String name, String content) {
        return "<meta property=\"" + name + "\" content=\"" + content + "\">";
    }

    private static String of(String html) {
        return PageSource.of("news.example.com", html);
    }

    @Test
    void aPortalIsNamedWithThePaper() {
        assertThat(PageSource.of("n.news.naver.com", meta("og:article:author", "매일경제 | 네이버"))).isEqualTo("네이버 뉴스, 매일경제");
        assertThat(PageSource.of("n.news.naver.com", meta("og:article:author", "매일경제"))).isEqualTo("네이버 뉴스, 매일경제");
        assertThat(PageSource.of("naver.me", meta("og:article:author", "매일경제 | 네이버"))).as("a short link").isEqualTo("네이버 뉴스, 매일경제");
        assertThat(of(meta("og:site_name", "네이버 뉴스") + "<META content='한국경제' name='twitter:creator'/>")).isEqualTo("네이버 뉴스, 한국경제");
        assertThat(PageSource.of("v.daum.net", meta("og:site_name", "Daum | 뉴스") + meta("og:article:author", "한겨레"))).isEqualTo("다음 뉴스, 한겨레");
        assertThat(PageSource.of("n.news.naver.com", "<title>기사</title>")).as("no guess of the paper").isEqualTo("네이버 뉴스");
        assertThat(of(meta("og:site_name", "네이버") + meta("og:article:author", "네이버"))).isEqualTo("네이버 뉴스");
        assertThat(of(meta("og:site_name", "네이버") + meta("og:article:author", "|"))).isEqualTo("네이버 뉴스");
    }

    @Test
    void elsewhereItIsTheSiteAndNotTheReporter() {
        assertThat(of(meta("og:article:author", "홍길동 기자") + meta("og:site_name", "전자신문 &amp; IT"))).isEqualTo("전자신문 & IT");
        assertThat(of(meta("og:article:author", "홍길동 기자"))).isEmpty();
        assertThat(of(meta("og:site_name", "네이버 블로그"))).isEqualTo("네이버 블로그");
        assertThat(of(meta("og:site_name", "https://news.example.com"))).isEmpty();
        assertThat(of(meta("og:site_name", "세상의 모든 소식을 ".repeat(9)))).isEmpty();
        assertThat(of("<title>글</title>")).isEmpty();
    }

    @Test
    void aPageNobodyKnowsTheNameOfIsCalledByItsAddress() {
        assertThat(PageSource.named("n.news.naver.com")).isEqualTo("네이버 뉴스");
        assertThat(PageSource.named("www.Example.com")).isEqualTo("example.com");
        assertThat(PageSource.named("m.shop.example.com")).isEqualTo("shop.example.com");
        assertThat(PageSource.named("m.com")).isEqualTo("m.com");
    }

    @Test
    void thePageGoesBeforeTheAi() {
        var answer = JsonMapper.builder().build().readTree("{\"source\":\"연합뉴스\",\"title\":\"제목\",\"summary\":\"요약\"}");
        assertThat(WrittenSummary.of(answer, "매일경제")).get().extracting(WrittenSummary::source).isEqualTo("매일경제");
        assertThat(WrittenSummary.of(answer, "")).get().extracting(WrittenSummary::source).isEqualTo("연합뉴스");
    }

    @Test
    void aTagThatNeverEndsDoesNotHideTheNextOne() {
        var site = meta("og:site_name", "전자신문");
        assertThat(of("<meta name=\"broken\" " + "x".repeat(3_000) + site)).isEqualTo("전자신문");
        assertThat(of("<meta>" + site + "<meta name=\"broken\"")).isEqualTo("전자신문");
        assertThat(of("<meta name=\"broken\" " + site)).as("one tag up to the first end").isEmpty();
    }

    /** Takes milliseconds: the limit is far away even on a busy server, and reading on from every tag would pass it. */
    @Test
    void aHugeBrokenPageIsReadInTime() {
        for (var broken : new String[]{"<meta ", "<meta name=", "<meta content=\"", "<"}) {
            var page = broken.repeat(3_000_000 / broken.length());
            assertTimeout(Duration.ofSeconds(5), () -> {
                for (var i = 0; i < 20; i++) {
                    of(page);
                }
            }, broken);
        }
    }
}
