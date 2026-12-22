package com.javaboard.repository.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** The one regular expression made of many words finds each of them as typed, whatever characters it has. */
class TextMatchTest {

    @Test
    void anyOfTheWordsIsFoundAsItIsTyped() {
        var words = List.of("대출 상담", "100%_할인", "a.b", "(광고)", "C++", "[특가]", "\\n", "^$|?*{1}", "이모지😀");
        var anyWord = Pattern.compile(TextMatch.anyOf(words));
        for (var word : words) {
            assertThat(anyWord.matcher("앞 " + word.toLowerCase() + " 뒤").find()).as(word).isTrue();
        }
        for (var other : List.of("대출상담", "100점 할인", "acb", "광고", "ccc", "특가", "n", "\n", "")) {
            assertThat(anyWord.matcher(other).find()).as(other).isFalse();
        }
    }
}
