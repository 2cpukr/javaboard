package com.javaboard.service.settings;

import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A period of whole days, months or years ("90일", "18개월", "5년") as settings hold and people read it, counted by the
 * calendar: five years are five years, leap days and all. Days are stored as the number alone ("90", "0" for none).
 */
public final class PeriodText {

    public static final String DAYS = "일";
    public static final String MONTHS = "개월";
    public static final String YEARS = "년";
    /** What can be picked beside the number, the shortest first. */
    public static final List<String> UNITS = List.of(DAYS, MONTHS, YEARS);
    private static final Pattern WRITTEN = Pattern.compile("(\\d{1,6})\\s*(일|개월|년)?");

    private PeriodText() {
    }

    /** A number with or without its unit (days); empty for anything else. Twelve months are a year. */
    public static Optional<Period> parse(String text) {
        var written = WRITTEN.matcher(text == null ? "" : text.strip());
        if (!written.matches()) {
            return Optional.empty();
        }
        int number = Integer.parseInt(written.group(1));
        var unit = written.group(2);
        return Optional.of(YEARS.equals(unit) ? Period.ofYears(number)
                : MONTHS.equals(unit) ? Period.ofMonths(number).normalized() : Period.ofDays(number));
    }

    /** The number of {@link #unit}s. */
    public static int amount(Period period) {
        return period.getDays() != 0 || period.isZero() ? period.getDays()
                : period.getMonths() != 0 ? Math.toIntExact(period.toTotalMonths()) : period.getYears();
    }

    public static String unit(Period period) {
        return period.getDays() != 0 || period.isZero() ? DAYS : period.getMonths() != 0 ? MONTHS : YEARS;
    }

    /** As a setting stores it. */
    static String stored(Period period) {
        var unit = unit(period);
        return amount(period) + (unit.equals(DAYS) ? "" : unit);
    }

    /** As people read it: "90일", "18개월", "2년". */
    public static String text(Period period) {
        return "%,d%s".formatted(amount(period), unit(period));
    }

    /** That many months: "18개월", "2년". */
    public static String months(int months) {
        return text(Period.ofMonths(months).normalized());
    }

    /** A range of months: "3개월~10년". */
    public static String months(int fewest, int most) {
        return months(fewest) + "~" + months(most);
    }

    public static Instant before(Instant time, Period period) {
        return time.atOffset(ZoneOffset.UTC).minus(period).toInstant();
    }

    public static Instant after(Instant time, Period period) {
        return time.atOffset(ZoneOffset.UTC).plus(period).toInstant();
    }
}
