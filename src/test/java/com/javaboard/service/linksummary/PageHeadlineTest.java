package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The title shown of a page with hardly any text: an article's, never that of a login or a check for bots. */
class PageHeadlineTest {

    private static String of(String title) {
        return PageHeadline.of("<title>다른 제목</title><meta property=\"og:site_name\" content=\"가나신문\"><meta property=\"og:title\" content=\"" + title + "\">");
    }

    @ParameterizedTest
    @ValueSource(strings = {"메모리 값 15% 올라", "로그인 없이 쓰는 지도 나왔다", "네이버 로그인 장애 2시간 만에 복구", "How sign in with passkeys works", "Error handling in Go",
            "500 companies to watch", "404 Media 창간 이야기: 기자 넷이 만든 신문", "보안 확인 절차 강화한다"})
    void anArticlesTitleIsShown(String title) {
        assertThat(of(title)).isEqualTo(title);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "가나신문", "로그인", "로그인 | 가나신문", "네이버 : 로그인", "가나신문 - 로그인이 필요합니다", "Facebook에 로그인", "Log in to Facebook", "Sign in - Google Accounts",
            "Just a moment...", "Attention Required! | Cloudflare", "Access Denied", "403 Forbidden", "404", "페이지를 찾을 수 없습니다.", "보안 확인"})
    void aLoginACheckOrAnErrorIsNot(String title) {
        assertThat(of(title)).isEmpty();
    }

    @Test
    void thePagesOwnNameAloneIsNotEnough() {
        assertThat(PageHeadline.of("<title>Just a moment...</title>")).isEmpty();
        assertThat(PageHeadline.of("<title>가나신문</title><div id=\"root\"></div>")).isEmpty();
    }
}
