package com.javaboard.service.linksummary;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RetryTimesTest {

    @Test
    void eachTimeIsCountedFromTheFirstTry() {
        var times = RetryTimes.parse(RetryTimes.FIRST).orElseThrow();
        assertThat(times).hasToString(RetryTimes.FIRST);
        assertThat(times.after(0)).contains(Duration.ofMinutes(10));
        assertThat(times.after(1)).contains(Duration.ofMinutes(20));
        assertThat(times.after(4)).contains(Duration.ofHours(18));
        assertThat(times.after(5)).isEmpty();
    }

    @Test
    void whatAnAdministratorWrites() {
        assertThat(RetryTimes.parse(" 90분 ,2시간,  168 시간 ")).hasValueSatisfying(times -> assertThat(times).hasToString("90분, 2시간, 168시간"));
        assertThat(RetryTimes.parse(" ")).hasValueSatisfying(never -> assertThat(never.after(0)).isEmpty());
        for (var bad : new String[]{"10", "0분", "10분 30분", "30분, 10분", "10분, 10분", "60분, 1시간", "169시간", "10분,", "하루",
                "1분,2분,3분,4분,5분,6분,7분,8분,9분,10분,11분"}) {
            assertThat(RetryTimes.parse(bad)).as(bad).isEmpty();
        }
    }
}
