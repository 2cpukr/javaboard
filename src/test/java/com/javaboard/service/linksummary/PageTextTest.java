package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** The words of a page sent to the AI: its title and article, without what stands around it. */
class PageTextTest {

    private static final String ARTICLE = "서버용 메모리 가격이 올랐습니다. ".repeat(20);

    @Test
    void aPageInAnotherLanguageIsForeign() {
        assertThat(PageText.of("<article>" + "The new card draws less power. ".repeat(20) + "</article>").foreign()).isTrue();
        assertThat(PageText.of("<article>" + "新しいカードは電力が少ない。".repeat(20) + "</article>").foreign()).isTrue();
        assertThat(PageText.of("<article>" + "새 카드는 전력을 덜 씁니다. ".repeat(20) + "</article>").foreign()).isFalse();
        assertThat(PageText.of("<article>" + "쿠버네티스 설정은 kubectl apply -f deployment.yaml로 넣습니다. ".repeat(9) + "</article>").foreign())
                .as("Korean with a lot of code").isFalse();
        assertThat(PageText.of("<article>" + "a".repeat(30_000) + "</article>", PageText.MAX_DETAIL_TEXT).text()).hasSize(PageText.MAX_DETAIL_TEXT);
    }

    @Test
    void theArticleWithoutMenusAndScripts() {
        var page = PageText.of("<html><head><title>메모리 &amp; 가격 - 신문</title><meta property=\"og:description\" content=\"광고\">"
                + "<SCRIPT>var x = '스크립트';</SCRIPT></head><body><nav>메뉴</nav><!-- 주석 --><article><p>" + ARTICLE
                + "</p><aside>관련 기사</aside></article><footer>회사 소개</footer></body></html>");
        assertThat(page.title()).isEqualTo("메모리 & 가격 - 신문");
        assertThat(page.text()).startsWith("서버용 메모리").doesNotContain("메뉴", "스크립트", "주석", "관련 기사", "회사 소개", "광고");
        assertThat(page.readable()).isTrue();
    }

    @Test
    void aPageWithoutAnArticleIsReadWhole() {
        assertThat(PageText.of("<body><header>머리</header><div>" + ARTICLE + "</div></body>").text()).startsWith("서버용");
        assertThat(PageText.of("<title>로그인</title><body>로그인하세요</body>").readable()).isFalse();
        assertThat(PageText.of("").readable()).isFalse();
    }

    @Test
    void aHugeBrokenPageIsReadOnce() {
        for (var broken : new String[]{"<nav>", "<", "<!--", "<article>", "</title", "&", "<script"}) {
            var page = broken.repeat(3_000_000 / broken.length());
            assertTimeout(Duration.ofSeconds(5), () -> PageText.of(page), broken);
        }
        assertThat(PageText.of("<p>" + ARTICLE.repeat(100)).text()).hasSize(PageText.MAX_TEXT);
    }
}
