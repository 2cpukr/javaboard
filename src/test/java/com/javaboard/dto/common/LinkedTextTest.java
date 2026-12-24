package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/** Web addresses in plain text become link pieces; punctuation after them and other schemes stay text. */
class LinkedTextTest {

    @Test
    void addressesAreCutOutWithoutTheirTrailingPunctuation() {
        assertThat(LinkedText.of("블로그(https://example.com/a?b=1), 깃허브 http://git.example.org.")).containsExactly(
                new LinkedText.Part("블로그(", null),
                new LinkedText.Part("https://example.com/a?b=1", "https://example.com/a?b=1"),
                new LinkedText.Part("), 깃허브 ", null),
                new LinkedText.Part("http://git.example.org", "http://git.example.org"),
                new LinkedText.Part(".", null));
    }

    @Test
    void aBracketOfTheAddressStaysInIt() {
        assertThat(links("https://en.wikipedia.org/wiki/Xeon_(brand)")).containsExactly("https://en.wikipedia.org/wiki/Xeon_(brand)");
        assertThat(links("(https://en.wikipedia.org/wiki/Xeon_(brand)).")).containsExactly("https://en.wikipedia.org/wiki/Xeon_(brand)");
        assertThat(links("자료(https://example.com/a), 옛 글 (https://example.com/b)")).containsExactly("https://example.com/a", "https://example.com/b");
    }

    /** Korean writing goes on without a space ("…html을 보세요"); an address may hold Korean of its own ("/wiki/제온"). */
    @Test
    void koreanRightAfterAnAddressIsTheSentenceGoingOn() {
        assertThat(LinkedText.of("https://example.com/a.html을 보세요")).containsExactly(
                new LinkedText.Part("https://example.com/a.html", "https://example.com/a.html"),
                new LinkedText.Part("을 보세요", null));
        assertThat(links("https://example.com(제조사)과 https://example.org/a?b=1에서")).containsExactly("https://example.com", "https://example.org/a?b=1");
        assertThat(links("https://namu.wiki/w/제온 https://example.com/찾기?q=서버+메모리")).containsExactly(
                "https://namu.wiki/w/제온", "https://example.com/찾기?q=서버+메모리");
    }

    /** Written on purpose to be slow or to run out of stack, a text is still cut at once. */
    @Test
    void aVeryLongAddressIsCutAtOnce() {
        assertThat(links("https://example.com/" + "/가".repeat(100_000))).hasSize(1);
        assertThat(links("https://example.com/a" + ")".repeat(100_000))).containsExactly("https://example.com/a");
        assertThat(links("https://a.kr/a가".repeat(20_000))).hasSize(20_000);
    }

    private static List<String> links(String text) {
        return LinkedText.of(text).stream().map(LinkedText.Part::href).filter(Objects::nonNull).toList();
    }

    @Test
    void otherSchemesAndBareSchemesStayText() {
        assertThat(LinkedText.of("javascript:alert(1) https:// ftp://x")).containsExactly(
                new LinkedText.Part("javascript:alert(1) https:// ftp://x", null));
        assertThat(LinkedText.of("")).isEmpty();
        assertThat(LinkedText.of(null)).isEmpty();
        assertThat(LinkedText.hasAddress("주소가 없는 글")).isFalse();
        assertThat(LinkedText.hasAddress(null)).isFalse();
    }
}
