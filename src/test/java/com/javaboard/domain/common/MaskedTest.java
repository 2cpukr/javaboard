package com.javaboard.domain.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MaskedTest {

    @Test
    void textShowsOnlyTheFirstFewCharacters() {
        assertThat(Masked.text("member1")).isEqualTo("me*****");
        assertThat(Masked.text("ab")).isEqualTo("a*");
        assertThat(Masked.text("averylongname")).isEqualTo("ave**********");
        assertThat(Masked.text(null)).isNull();
    }

    @Test
    void anEmailKeepsItsDomain() {
        assertThat(Masked.email("abcdef@gmail.com")).isEqualTo("ab****@gmail.com");
        assertThat(Masked.email("a@b.kr")).isEqualTo("a@b.kr");
        assertThat(Masked.email("nomail")).isEqualTo("no****");
        assertThat(Masked.email(null)).isNull();
    }
}
