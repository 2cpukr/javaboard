package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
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

    @Test
    void aTimeInASentenceIsSaidAsPeopleDo() {
        when(timeZone.zone()).thenReturn(ZoneId.of("Asia/Seoul"));
        assertThat(displayTime.spoken(Instant.parse("2027-01-10T09:00:00Z"))).isEqualTo("1월 10일 오후 6시");
        assertThat(displayTime.spoken(Instant.parse("2027-01-10T00:05:00Z"))).isEqualTo("1월 10일 오전 9시 5분");
        assertThat(displayTime.spoken(Instant.parse("2027-01-10T03:00:00Z"))).isEqualTo("1월 10일 오후 12시");
        assertThat(displayTime.spoken(Instant.parse("2027-01-09T15:00:00Z"))).isEqualTo("1월 10일 오전 0시");
    }

    /** An open post drops the time on the same day as the lists do. */
    @Test
    void anOpenPostTellsTheTimeOnlyWhileListsDo() {
        var zone = ZoneId.of("Asia/Seoul");
        when(timeZone.zone()).thenReturn(zone);
        var midnight = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        assertThat(displayTime.formatShort(midnight)).isEqualTo("00:00");
        assertThat(displayTime.formatOpen(midnight)).isEqualTo(LocalDate.now(zone) + " 00:00");

        var before = midnight.minusSeconds(1);
        assertThat(displayTime.formatShort(before)).doesNotContain(":");
        assertThat(displayTime.formatOpen(before)).isEqualTo(LocalDate.now(zone).minusDays(1).toString());
        assertThat(displayTime.formatOpen(null)).isNull();
    }

    @Test
    void aDayAndTimeHasItsYearOnlyWhenThatIsNotThisOne() {
        var zone = ZoneId.of("Asia/Seoul");
        when(timeZone.zone()).thenReturn(zone);
        var newYear = LocalDate.now(zone).withDayOfYear(1).atStartOfDay(zone).toInstant();
        assertThat(displayTime.formatDayTime(newYear)).isEqualTo("01-01 00:00");
        assertThat(displayTime.formatDayTime(newYear.minusSeconds(60)))
                .isEqualTo((LocalDate.now(zone).getYear() - 1) + "-12-31 23:59");
        assertThat(displayTime.formatDayTime(null)).isNull();
    }
}
