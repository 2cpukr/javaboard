package com.javaboard.service.common;

import com.javaboard.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The addresses banners and popups may lead to: as people write them, but only pages of the web. */
class LinkUrlsTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com", "http://example.com/event?id=1#top", "HTTPS://www.example.com/", "https://localhost:8080/x"})
    void wholeAddressesStayAsTheyAre(String link) {
        assertThat(LinkUrls.checked(link)).isEqualTo(link);
    }

    @ParameterizedTest
    @CsvSource({"www.example.com,https://www.example.com", "example.co.kr/event?id=1,https://example.co.kr/event?id=1",
            "shop.example.com:8443/a,https://shop.example.com:8443/a"})
    void anAddressWithoutItsBeginningIsGivenOne(String typed, String link) {
        assertThat(LinkUrls.checked(typed)).isEqualTo(link);
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "JavaScript:alert(1)//www.example.com", "data:text/html,x", "/admin", "//example.com", "event",
            "admin@example.com", "www.example.com@evil.example", "www.example.com javascript:alert(1)", "ftp://example.com/a", "https://", "mailto:a@example.com"})
    void anythingElseIsRefused(String link) {
        assertThatThrownBy(() -> LinkUrls.checked(link)).isInstanceOf(BusinessException.class)
                .hasMessage("링크 주소를 https://www.example.com처럼 적어 주세요.");
    }

    @Test
    void noLinkStaysNone() {
        assertThat(LinkUrls.checked(null)).isNull();
    }
}
