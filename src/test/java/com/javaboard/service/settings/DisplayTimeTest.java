package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A period as administrators read it: in days, with a time only where it does not start or end with a day. */
class DisplayTimeTest {

    private final ServiceTimeZone timeZone = mock(ServiceTimeZone.class);
    private final DisplayTime displayTime = new DisplayTime(timeZone);

    @Test
    void aPeriodOfWholeDaysIsToldInDays() {
        when(timeZone.zone()).thenReturn(ZoneId.of("Asia/Seoul"));
        var newYear = Instant.parse("2026-12-31T15:00:00Z");
        assertThat(displayTime.periodStart(newYear)).isEqualTo("2027-01-01");
        assertThat(displayTime.periodEnd(newYear)).as("shown until the day before is over").isEqualTo("2026-12-31");
        assertThat(displayTime.periodStart(newYear.plusSeconds(9 * 3600))).isEqualTo("2027-01-01 09:00");
        assertThat(displayTime.periodEnd(newYear.plusSeconds(18 * 3600))).isEqualTo("2027-01-01 18:00");
        assertThat(displayTime.periodStart(null)).isNull();
        assertThat(displayTime.periodEnd(null)).isNull();
    }

    @Test
    void daysAreThoseOfTheServiceTimeZone() {
        when(timeZone.zone()).thenReturn(ZoneId.of("UTC"));
        assertThat(displayTime.periodEnd(Instant.parse("2026-12-31T15:00:00Z"))).isEqualTo("2026-12-31 15:00");
        assertThat(displayTime.periodEnd(Instant.parse("2027-01-01T00:00:00Z"))).isEqualTo("2026-12-31");
    }
}
