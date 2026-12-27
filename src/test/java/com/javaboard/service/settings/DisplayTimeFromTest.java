package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/** From when a member may write again, as told to them. */
class DisplayTimeFromTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    @Test
    void secondsWithinAMinuteThenTheTimeWithItsDayWhenNotToday() {
        var zone = Mockito.mock(ServiceTimeZone.class);
        Mockito.when(zone.zone()).thenReturn(ZONE);
        var times = new DisplayTime(zone);
        assertThat(times.from(Instant.now().plusMillis(41_900))).isEqualTo("42초 뒤에");
        assertThat(times.from(Instant.now().minusSeconds(5))).as("just over").isEqualTo("1초 뒤에");

        var today = Instant.now().atZone(ZONE).toLocalDate();
        assertThat(times.from(today.plusDays(1).atTime(16, 44, 20).atZone(ZONE).toInstant())).endsWith("16:45부터");
        assertThat(times.from(today.plusDays(1).atTime(23, 0).atZone(ZONE).toInstant())).isEqualTo("내일 23:00부터");
        var later = today.plusDays(3);
        assertThat(times.from(later.atTime(9, 5).atZone(ZONE).toInstant()))
                .isEqualTo(later.getMonthValue() + "월 " + later.getDayOfMonth() + "일 09:05부터");
        assertThat(times.from(Instant.now().plus(Duration.ofMinutes(3)))).endsWith("부터");
    }
}
