package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.Period;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Periods are typed in days, months or years, and counted by the calendar. */
class PeriodSettingTest {

    private final PeriodSetting setting = new PeriodSetting("test.period", Period.ofDays(90), 0, 3650);
    private final PeriodSetting kept = new PeriodSetting("test.kept", Period.ofDays(90), 31, 400);

    @Test
    void aPeriodIsSavedInOneForm() {
        var definition = setting.definition("기간", "안 됨");
        assertThat(definition.defaultValue()).isEqualTo("90");
        assertThat(definition.normalize(" 90 ")).contains("90");
        assertThat(definition.normalize("90일")).contains("90");
        assertThat(definition.normalize("18개월")).contains("18개월");
        assertThat(definition.normalize("24 개월")).contains("2년");
        assertThat(definition.normalize("5년")).contains("5년");
        assertThat(definition.normalize("0년")).contains("0");
        assertThat(definition.normalize("10년")).contains("10년");
        for (var refused : new String[] {null, "", "년", "-1", "1.5년", "3651", "11년", "121개월", "5주", "9999999"}) {
            assertThat(definition.normalize(refused)).as(refused).isEmpty();
        }
        assertThat(kept.definition("기간", "안 됨").normalize("0")).isEmpty();
        assertThat(kept.definition("기간", "안 됨").normalize("30")).isEmpty();
        assertThat(kept.definition("기간", "안 됨").normalize("1개월")).contains("1개월");
        assertThat(kept.definition("기간", "안 됨").normalize("2년")).isEmpty();
    }

    @Test
    void aStoredPeriodIsAlwaysOneTheFeatureCanUse() {
        assertThat(setting.read("365")).isEqualTo(Period.ofDays(365));
        assertThat(setting.read("5년")).isEqualTo(Period.ofYears(5));
        assertThat(setting.read("0").isZero()).isTrue();
        assertThat(setting.read(null)).isEqualTo(Period.ofDays(90));
        assertThat(setting.read("many")).isEqualTo(Period.ofDays(90));
        assertThat(kept.read("1")).isEqualTo(Period.ofDays(31));
        assertThat(kept.read("3년")).isEqualTo(Period.ofDays(400));
        assertThatThrownBy(() -> new PeriodSetting("test.period", Period.ofYears(2), 31, 400)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void yearsAndMonthsFollowTheCalendar() {
        var start = Instant.parse("2027-01-02T03:04:05Z");
        assertThat(PeriodText.after(start, Period.ofYears(5))).isEqualTo("2032-01-02T03:04:05Z");
        assertThat(PeriodText.before(start, Period.ofMonths(1))).isEqualTo("2026-12-02T03:04:05Z");
        assertThat(PeriodText.after(start, Period.ofDays(1))).isEqualTo("2027-01-03T03:04:05Z");
    }

    @Test
    void peopleReadANumberWithItsUnit() {
        assertThat(PeriodText.text(Period.ofDays(1825))).isEqualTo("1,825일");
        assertThat(PeriodText.months(24)).isEqualTo("2년");
        assertThat(PeriodText.months(18)).isEqualTo("18개월");
        assertThat(PeriodText.months(3, 120)).isEqualTo("3개월~10년");
    }
}
