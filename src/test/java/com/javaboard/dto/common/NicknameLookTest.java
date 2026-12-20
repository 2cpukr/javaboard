package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NicknameLookTest {

    @Test
    void nicknamesThatReadTheSameShareAKey() {
        assertThat(NicknameLook.key("Tester")).isEqualTo(NicknameLook.key("tester")).isEqualTo("tester");
        assertThat(NicknameLook.key("ａｌｉｃｅ")).isEqualTo("alice");
        assertThat(NicknameLook.key("앨  리스")).isEqualTo(NicknameLook.key("앨리스")).isEqualTo("앨리스");
        assertThat(NicknameLook.key("앨리스\u0301")).isEqualTo("앨리스");
        assertThat(NicknameLook.key("앨리스\u200b")).isEqualTo("앨리스");
        assertThat(NicknameLook.key("café")).isEqualTo("cafe");
    }

    @Test
    void differentNicknamesKeepDifferentKeys() {
        assertThat(NicknameLook.key("앨리스")).isNotEqualTo(NicknameLook.key("앨리수"));
        assertThat(NicknameLook.key("a.b")).isNotEqualTo(NicknameLook.key("ab"));
        assertThat(NicknameLook.key("가나")).isNotEqualTo(NicknameLook.key("가다"));
    }

    @Test
    void hiddenCharactersAndBlankNicknamesAreFound() {
        for (var hidden : new String[] {"앨리스\u200b", "앨리스\u00a0", "\u3164\u3164", "\u2800\u2800\u2800",
                "\u202e스리앨", "관\u200d리", "앨리스\uDB40\uDC41", "앨\u3000리스", "  ", "\u0301\u0301"}) {
            assertThat(NicknameLook.hasHiddenCharacter(hidden)).as(hidden).isTrue();
        }
        for (var plain : new String[] {"앨리스", "Tester 2", "ａｌｉｃｅ", "café", "별★", "山田太郎", "😀웃음"}) {
            assertThat(NicknameLook.hasHiddenCharacter(plain)).as(plain).isFalse();
        }
    }

    @Test
    void aKeyNeverOutgrowsItsColumn() {
        assertThat(NicknameLook.key("\uFDFA".repeat(80)).length()).isLessThanOrEqualTo(NicknameLook.MAX_KEY_LENGTH);
    }
}
