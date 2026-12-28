package com.javaboard.service.minigame.vote;

import com.javaboard.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a side may say, and the stock of questions kept to the same rules. */
class DailyVoteTextTest {

    @Test
    void spacesAreMadeSingle() {
        assertThat(DailyVoteText.clean("  라면   국물 ", "choiceA")).isEqualTo("라면 국물");
        assertThat(DailyVoteText.clean("Node.js", "choiceA")).isEqualTo("Node.js");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "열여섯글자가넘는아주긴후보입니다요", "http://a.b", "www.a", "spam.com", "a.co.kr"})
    void refused(String typed) {
        assertThatThrownBy(() -> DailyVoteText.clean(typed, "choiceA")).isInstanceOf(BusinessException.class);
    }

    @Test
    void theStockHasAHundredDifferentQuestionsAndBeginsAgain() {
        var stock = new DailyVoteStock(new ClassPathResource("minigame/daily-vote-questions.txt"));
        assertThat(stock.size()).isGreaterThanOrEqualTo(100);
        var seen = new HashSet<DailyVoteStock.Question>();
        for (int number = 1; number <= stock.size(); number++) {
            assertThat(seen.add(stock.at(number))).as("question %d", number).isTrue();
        }
        assertThat(stock.at(stock.size() + 1)).isEqualTo(stock.at(1));
    }

    @Test
    void aWrongLineStopsTheStart() {
        assertThatThrownBy(() -> new DailyVoteStock(new ByteArrayResource("# 메모\n하나뿐".getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("하나뿐");
    }
}
