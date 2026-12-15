package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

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
    void otherSchemesAndBareSchemesStayText() {
        assertThat(LinkedText.of("javascript:alert(1) https:// ftp://x")).containsExactly(
                new LinkedText.Part("javascript:alert(1) https:// ftp://x", null));
        assertThat(LinkedText.of("")).isEmpty();
        assertThat(LinkedText.of(null)).isEmpty();
    }
}
