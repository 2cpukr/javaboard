package com.javaboard.service.minigame.vote;

import com.javaboard.dto.minigame.vote.DailyVoteQuestionList;
import com.javaboard.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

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
    void bothBoxesAreToldAtOnce() {
        assertThatThrownBy(() -> DailyVoteText.Choices.of("", "www.a")).isInstanceOfSatisfying(BusinessException.class,
                refused -> assertThat(refused.getErrors()).containsOnlyKeys("choiceA", "choiceB"));
    }

    @Test
    void theStockHasAHundredDifferentQuestions() {
        var stock = new DailyVoteStock(new ClassPathResource("minigame/daily-vote-questions.txt"));
        assertThat(stock.questions()).hasSizeGreaterThanOrEqualTo(100).doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource({"0, 0일", "3, 21일", "8, 56일", "9, 약 2개월", "97, 약 1년 10개월", "105, 약 2년"})
    void howLongTheKeptQuestionsLast(int waiting, String lasts) {
        var row = new DailyVoteQuestionList.Row(1L, "산", "바다", null, null, null);
        assertThat(new DailyVoteQuestionList(Collections.nCopies(waiting, row), List.of(), 7, 15, 0).lasts()).isEqualTo(lasts);
    }

    @Test
    void aWrongLineStopsTheStart() {
        assertThatThrownBy(() -> new DailyVoteStock(new ByteArrayResource("# 메모\n하나뿐".getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("하나뿐");
    }
}
