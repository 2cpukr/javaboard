package com.javaboard.service.ratelimit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RequestRuleTest {

    @Test
    void aLineTellsAdministratorsUnlessItSaysNot() {
        var rules = RequestRule.parse("1분 100 알림 없음\n10분  300알림 없음\r\n\n1시간 2000").orElseThrow();
        assertThat(rules).extracting(RequestRule::alerts).containsExactly(false, false, true);
        assertThat(rules).extracting(line -> line.rule().text()).containsExactly("1분 100", "10분 300", "1시간 2000");
        assertThat(RequestRule.join(rules)).isEqualTo("1분 100 알림 없음\n10분 300 알림 없음\n1시간 2000");
        assertThat(RequestRule.parse("")).contains(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"알림 없음", "1분 알림 없음", "1분 100 알림", "1분 5\n1분 9 알림 없음", "1분 5\n60초 9", "0분 5", "1분 0", "31일 5", "1분 -3"})
    void whatIsNoLimitIsRefused(String value) {
        assertThat(RequestRule.parse(value)).isEmpty();
    }
}
