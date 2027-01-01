package com.javaboard.service.linksummary;

import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.ServiceTimeZone;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;

/** The days of "오늘의 링크" in the service time zone, and what they are called. */
@Component
class LinkDays {

    private final ServiceTimeZone timeZone;
    private final DisplayTime displayTime;

    LinkDays(ServiceTimeZone timeZone, DisplayTime displayTime) {
        this.timeZone = timeZone;
        this.displayTime = displayTime;
    }

    LocalDate today() {
        return LocalDate.now(timeZone.zone());
    }

    LocalDate of(Instant time) {
        return time.atZone(timeZone.zone()).toLocalDate();
    }

    Instant start(LocalDate day) {
        return day.atStartOfDay(timeZone.zone()).toInstant();
    }

    /** "12월 30일", and with the year once that could be another one's. */
    String name(LocalDate day) {
        return name(day, today());
    }

    static String name(LocalDate day, LocalDate today) {
        return day.isAfter(today.minusMonths(6)) ? monthAndDay(day) : fullNameOf(day);
    }

    /** When a post was written, always with the time (user decision 2027-01-01): "12-30 08:10". */
    String written(Instant time) {
        return displayTime.formatDayTime(time);
    }

    /** "2026년 12월 30일". */
    String fullName(LocalDate day) {
        return fullNameOf(day);
    }

    private static String fullNameOf(LocalDate day) {
        return day.getYear() + "년 " + monthAndDay(day);
    }

    private static String monthAndDay(LocalDate day) {
        return day.getMonthValue() + "월 " + day.getDayOfMonth() + "일";
    }
}
