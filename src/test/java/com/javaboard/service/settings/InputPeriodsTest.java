package com.javaboard.service.settings;

import com.javaboard.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InputPeriodsTest {

    private static final Instant NOW = Instant.parse("2026-12-20T00:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(3600);

    private final DisplayTime displayTime = mock(DisplayTime.class);
    private final InputPeriods periods = new InputPeriods(displayTime);

    InputPeriodsTest() {
        when(displayTime.fromInput(anyString())).thenReturn(Optional.empty());
        when(displayTime.fromInput("past")).thenReturn(Optional.of(NOW.minusSeconds(60)));
        when(displayTime.fromInput("now")).thenReturn(Optional.of(NOW));
        when(displayTime.fromInput("later")).thenReturn(Optional.of(LATER));
    }

    @Test
    void optionalPeriodsMayLeaveEitherBlank() {
        assertThat(periods.optional(" ", null)).isEqualTo(new InputPeriods.Period(null, null));
        assertThat(periods.optional("now", "")).isEqualTo(new InputPeriods.Period(NOW, null));
        assertThat(periods.optional("", "later")).isEqualTo(new InputPeriods.Period(null, LATER));
        assertThatThrownBy(() -> periods.optional("bad", "")).isInstanceOf(BusinessException.class)
                .hasMessage("시작 일시를 올바르게 입력하세요.");
        assertThatThrownBy(() -> periods.optional("later", "now")).isInstanceOf(BusinessException.class)
                .hasMessage("끝 일시는 시작 일시 뒤여야 합니다.");
    }

    @Test
    void periodsFromNowStartNowAtTheEarliestAndNeedAnEnd() {
        assertThat(periods.fromNow("", "later", NOW, "마감 일시")).isEqualTo(new InputPeriods.Period(NOW, LATER));
        assertThat(periods.fromNow("past", "later", NOW, "마감 일시")).isEqualTo(new InputPeriods.Period(NOW, LATER));
        assertThatThrownBy(() -> periods.fromNow("", "", NOW, "마감 일시")).isInstanceOf(BusinessException.class)
                .hasMessage("마감 일시를 입력하세요.");
        assertThatThrownBy(() -> periods.fromNow("later", "now", NOW, "끝나는 일시"))
                .isInstanceOf(BusinessException.class).hasMessage("끝나는 일시는 시작 일시(비우면 지금) 이후여야 합니다.");
        assertThat(periods.end("later", "마감 일시")).isEqualTo(LATER);
    }
}
