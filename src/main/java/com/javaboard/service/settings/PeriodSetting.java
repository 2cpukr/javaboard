package com.javaboard.service.settings;

import java.time.Period;
import java.util.Optional;

/**
 * A setting of days, months or years ({@link PeriodText}), written once like {@link NumberSetting}: its default, and the
 * fewest and most days it may be. {@link SettingCache#period} reads it.
 */
public record PeriodSetting(String key, Period defaultValue, int minDays, int maxDays) {

    public PeriodSetting {
        if (minDays > maxDays || tooShort(defaultValue, minDays) || tooLong(defaultValue, maxDays)) {
            throw new IllegalArgumentException("The default of " + key + " is outside its range");
        }
    }

    /** The settings screen's declaration: saving a value outside the range fails with {@code invalidMessage}. */
    public SiteSettingDefinition definition(String description, String invalidMessage) {
        return new SiteSettingDefinition(key, SiteSettingDefinition.PERIOD, PeriodText.stored(defaultValue), description,
                value -> PeriodText.parse(value).filter(period -> !tooShort(period, minDays) && !tooLong(period, maxDays))
                        .map(PeriodText::stored), invalidMessage);
    }

    /** A stored value for use: missing or unreadable gives the default, outside the range the nearest end. */
    public Period read(String value) {
        return PeriodText.parse(value).map(period -> tooShort(period, minDays) ? Period.ofDays(minDays)
                : tooLong(period, maxDays) ? Period.ofDays(maxDays) : period).orElse(defaultValue);
    }

    /** A month passes for 31 days here and for 30 below, so that "1개월" and "10년" are not refused for a day. */
    private static boolean tooShort(Period period, int days) {
        return days(period, 31) < days;
    }

    private static boolean tooLong(Period period, int days) {
        return days(period, 30) > days;
    }

    private static long days(Period period, int month) {
        return period.getYears() * 365L + (long) period.getMonths() * month + period.getDays();
    }
}
