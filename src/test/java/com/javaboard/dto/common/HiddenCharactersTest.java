package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HiddenCharactersTest {

    @Test
    void textOfSpacesAndInvisibleCharactersShowsNothing() {
        assertThat(HiddenCharacters.showsNothing(null)).isTrue();
        assertThat(HiddenCharacters.showsNothing("")).isTrue();
        assertThat(HiddenCharacters.showsNothing(" \t\r\n")).isTrue();
        assertThat(HiddenCharacters.showsNothing("\u3000\u00A0\u200B\u200D\uFEFF\u3164\u115F\u2800\u202E")).isTrue();
    }

    @Test
    void anythingThatShowsIsText() {
        assertThat(HiddenCharacters.showsNothing("\u3000가\u3000")).isFalse();
        assertThat(HiddenCharacters.showsNothing(".")).isFalse();
        assertThat(HiddenCharacters.showsNothing("ㅋ")).isFalse();
        assertThat(HiddenCharacters.showsNothing("\uD83D\uDC4D")).isFalse();
        assertThat(HiddenCharacters.showsNothing("\u0301")).as("a lone accent mark shows").isFalse();
    }
}
