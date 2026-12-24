package com.javaboard.service.settings;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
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
        var zone = timeZone.zone();
        var day = time.atZone(zone).toLocalDate();
        var today = LocalDate.now(zone);
        if (day.equals(today)) {
            return format(time, TIME_FORMAT);
        }
        return format(time, day.getYear() == today.getYear() ? MONTH_DAY_FORMAT : DATE_FORMAT);
    }

    private String format(Instant time, DateTimeFormatter format) {
        return time != null ? format.withZone(timeZone.zone()).format(time) : null;
    }
}
