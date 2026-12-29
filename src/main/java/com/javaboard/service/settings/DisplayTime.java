package com.javaboard.service.settings;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.time.format.DateTimeFormatter;

/**
 * How the admin screens and API show a point in time: {@code yyyy-MM-dd HH:mm:ss} in the service's time zone
 * ({@link ServiceTimeZone}), not the server's; {@link #formatDate} gives only the day ({@code yyyy-MM-dd}).
 */
@Component
public class DisplayTime {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_DAY_FORMAT = DateTimeFormatter.ofPattern("MM-dd");
    private static final DateTimeFormatter MONTH_DAY_TIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** The value of an {@code <input type="datetime-local">}. */
    private static final DateTimeFormatter INPUT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private final ServiceTimeZone timeZone;

    public DisplayTime(ServiceTimeZone timeZone) {
        this.timeZone = timeZone;
    }

    /** The formatted time, or {@code null} when there is none. */
    public String format(Instant time) {
        return format(time, FORMAT);
    }

    /** The day of the time in the service time zone, e.g. {@code 2026-12-04}, or {@code null} when there is none. */
    public String formatDate(Instant time) {
        return format(time, DATE_FORMAT);
    }

    /** {@code HH:mm} in the service time zone, or {@code null} when there is none. */
    public String formatTime(Instant time) {
        return format(time, TIME_FORMAT);
    }

    /** {@code yyyy-MM-dd HH:mm} in the service time zone, or {@code null} when there is none. */
    public String formatMinutes(Instant time) {
        return format(time, MINUTE_FORMAT);
    }

    /** The time as an {@code <input type="datetime-local">} value in the service time zone; empty when there is none. */
    public String toInput(Instant time) {
        return time == null ? "" : format(time, INPUT_FORMAT);
    }

    /** Now as {@link #toInput} writes it, for a form that weighs what is typed against the site's clock. */
    public String nowInput() {
        return toInput(Instant.now());
    }

    /** A date and time entered in the service time zone (a form's datetime-local field) as a point in time; null stays null. */
    public Instant toInstant(LocalDateTime time) {
        return time == null ? null : time.atZone(timeZone.zone()).toInstant();
    }

    /** The start of a day in the service time zone, for lists narrowed to days; null stays null. */
    public Instant startOf(LocalDate day) {
        return day == null ? null : day.atStartOfDay(timeZone.zone()).toInstant();
    }

    /** The end of a day in the service time zone (the start of the next), for what lasts through that day; null stays null. */
    public Instant endOf(LocalDate day) {
        return day == null ? null : day.plusDays(1).atStartOfDay(timeZone.zone()).toInstant();
    }

    /** The day {@link #endOf} was given, e.g. {@code 2026-12-04}, or {@code null} when there is none. */
    public String lastDay(Instant end) {
        return end == null ? null : formatDate(end.minusSeconds(1));
    }

    /**
     * When something shown for a period starts, for lists: its day, with the time ({@code yyyy-MM-dd HH:mm}) when it does
     * not start with the day; {@code null} when there is none.
     */
    public String periodStart(Instant start) {
        return startsDay(start) ? formatDate(start) : formatMinutes(start);
    }

    /** When it ends, for "until ...": the last day it is shown, or the time it ends within that day; {@code null} when there is none. */
    public String periodEnd(Instant end) {
        return startsDay(end) ? lastDay(end) : formatMinutes(end);
    }

    private boolean startsDay(Instant time) {
        return time != null && time.equals(startOf(time.atZone(timeZone.zone()).toLocalDate()));
    }

    /** The time as people say it, for a sentence: {@code 1월 10일 오후 6시}, with the minutes when there are any. */
    public String spoken(Instant time) {
        var at = time.atZone(timeZone.zone());
        int hour = at.getHour() % 12 == 0 && at.getHour() > 0 ? 12 : at.getHour() % 12;
        return at.getMonthValue() + "월 " + at.getDayOfMonth() + "일 " + (at.getHour() < 12 ? "오전 " : "오후 ") + hour + "시"
                + (at.getMinute() == 0 ? "" : " " + at.getMinute() + "분");
    }

    /** Today in the service time zone, e.g. {@code 2026-12-04}. */
    public String today() {
        return formatDate(Instant.now());
    }

    /**
     * A typed {@code <input type="datetime-local">} value ({@code yyyy-MM-ddTHH:mm}, seconds allowed) read in the
     * service time zone; empty when blank or not a date and time.
     */
    public Optional<Instant> fromInput(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDateTime.parse(value.strip()).atZone(timeZone.zone()).toInstant());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /**
     * A short time for lists: {@code HH:mm} today, {@code MM-dd} earlier this year, {@code yyyy-MM-dd} before that (all
     * in the service time zone), or {@code null} when there is none.
     */
    public String formatShort(Instant time) {
        if (time == null) {
            return null;
        }
        if (isToday(time)) {
            return format(time, TIME_FORMAT);
        }
        return format(time, isThisYear(time) ? MONTH_DAY_FORMAT : DATE_FORMAT);
    }

    /** The day and time where there is little room: {@code MM-dd HH:mm}, with the year when it is not this one; {@code null} when there is none. */
    public String formatDayTime(Instant time) {
        return time == null ? null : format(time, isThisYear(time) ? MONTH_DAY_TIME_FORMAT : MINUTE_FORMAT);
    }

    /**
     * From when something may be done, told to the one who waits: "42초 뒤에" within a minute, otherwise the time of day
     * rounded up to the minute, "16:45부터", with its day when that is not today: "내일 16:45부터", "12월 30일 16:45부터".
     */
    public String from(Instant time) {
        var now = Instant.now();
        long seconds = Math.max(1, Duration.between(now, time).plusMillis(999).toSeconds());
        if (seconds < 60) {
            return seconds + "초 뒤에";
        }
        var at = time.plusSeconds(59).atZone(timeZone.zone()).truncatedTo(ChronoUnit.MINUTES);
        var today = now.atZone(timeZone.zone()).toLocalDate();
        var day = at.toLocalDate();
        var said = day.equals(today) ? "" : day.equals(today.plusDays(1)) ? "내일 "
                : day.getMonthValue() + "월 " + day.getDayOfMonth() + "일 ";
        return said + TIME_FORMAT.format(at) + "부터";
    }

    /**
     * The time of an open post and its comments, which have room for the whole day: {@code yyyy-MM-dd HH:mm} while lists
     * ({@link #formatShort}) tell the time, today, and {@code yyyy-MM-dd} once they no longer do; {@code null} when there is none.
     */
    public String formatOpen(Instant time) {
        return time != null && isToday(time) ? formatMinutes(time) : formatDate(time);
    }

    private boolean isThisYear(Instant time) {
        var zone = timeZone.zone();
        return time.atZone(zone).getYear() == LocalDate.now(zone).getYear();
    }

    private boolean isToday(Instant time) {
        var zone = timeZone.zone();
        return time.atZone(zone).toLocalDate().equals(LocalDate.now(zone));
    }

    private String format(Instant time, DateTimeFormatter format) {
        return time != null ? format.withZone(timeZone.zone()).format(time) : null;
    }
}
