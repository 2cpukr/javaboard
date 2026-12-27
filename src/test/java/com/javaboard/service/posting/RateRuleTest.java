package com.javaboard.service.posting;

import com.javaboard.service.settings.DurationText;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Typed time windows and rules: what is accepted and how it is stored. */
class RateRuleTest {

    @Test
    void durationsAreANumberAndAUnitOrZero() {
        assertThat(DurationText.parse("30초")).contains(Duration.ofSeconds(30));
        assertThat(DurationText.parse(" 10 분 ")).contains(Duration.ofMinutes(10));
        assertThat(DurationText.parse("2시간")).contains(Duration.ofHours(2));
        assertThat(DurationText.parse("1일")).contains(Duration.ofDays(1));
        assertThat(DurationText.parse("0")).contains(Duration.ZERO);
        assertThat(DurationText.parse("366일")).isEmpty();
        assertThat(DurationText.parse("10")).isEmpty();
        assertThat(DurationText.parse("1주")).isEmpty();
        assertThat(DurationText.parse(null)).isEmpty();

        assertThat(DurationText.format(Duration.ofMinutes(60))).isEqualTo("1시간");
        assertThat(DurationText.format(Duration.ofMinutes(90))).isEqualTo("90분");
        assertThat(DurationText.format(Duration.ofHours(48))).isEqualTo("2일");
        assertThat(DurationText.format(Duration.ofSeconds(45))).isEqualTo("45초");
    }

    @Test
    void rulesAreOnePerLineWithDistinctWindows() {
        var rules = RateRule.parse("1분 5\n\n 60분 10 \n1일 20").orElseThrow();
        assertThat(rules).containsExactly(new RateRule(Duration.ofMinutes(1), 5), new RateRule(Duration.ofHours(1), 10),
                new RateRule(Duration.ofDays(1), 20));
        assertThat(RateRule.join(rules)).isEqualTo("1분 5\n1시간 10\n1일 20");
        assertThat(rules.getFirst().sentence()).isEqualTo("1분에 5개");
        assertThat(RateRule.parse("")).contains(List.of());

        assertThat(RateRule.parse("1분 5\n60초 3")).as("same window").isEmpty();
        assertThat(RateRule.parse("1분")).isEmpty();
        assertThat(RateRule.parse("1분 0")).isEmpty();
        assertThat(RateRule.parse("0 5")).isEmpty();
        assertThat(RateRule.parse("31일 5")).isEmpty();
        assertThat(RateRule.parse("1분 다섯")).isEmpty();
        assertThat(RateRule.parse("1초 1\n2초 1\n3초 1\n4초 1\n5초 1\n6초 1\n7초 1\n8초 1\n9초 1\n10초 1\n11초 1"))
                .as("eleven rules").isEmpty();
    }
}
