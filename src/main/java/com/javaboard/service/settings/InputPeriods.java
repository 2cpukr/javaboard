package com.javaboard.service.settings;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * A start and an end typed in a form ({@code startsAt}, {@code endsAt}): datetime-local values in the service time
 * zone ({@link DisplayTime#fromInput}). A value that is not a date and time, or an end not after the start, is refused
 * with 409 on its field. Two kinds: {@link #optional} (group and site-wide notices: either may be blank) and
 * {@link #fromNow} (polls and giveaways: a blank or past start is now, the end is required).
 */
@Component
public class InputPeriods {

    /** A start and an end; in {@link #optional} either may be {@code null}. */
    public record Period(Instant startsAt, Instant endsAt) {
    }

    private final DisplayTime displayTime;

    public InputPeriods(DisplayTime displayTime) {
        this.displayTime = displayTime;
    }

    /** A blank start is at once and a blank end is no end. */
    public Period optional(String startsAt, String endsAt) {
        Instant start = blank(startsAt) ? null : time(startsAt, "startsAt", "시작 일시를 올바르게 입력하세요.");
        Instant end = blank(endsAt) ? null : time(endsAt, "endsAt", "끝 일시를 올바르게 입력하세요.");
        if (start != null && end != null && !end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "끝 일시는 시작 일시 뒤여야 합니다.");
        }
        return new Period(start, end);
    }

    /**
     * A blank or past start is {@code now}; the end is required and after the start. {@code endName} names the end in
     * the messages ("마감 일시", "끝나는 일시").
     */
    public Period fromNow(String startsAt, String endsAt, Instant now, String endName) {
        var start = blank(startsAt) ? now : time(startsAt, "startsAt", "시작 일시를 올바르게 입력하세요.");
        if (start.isBefore(now)) {
            start = now;
        }
        var end = end(endsAt, endName);
        if (!end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", endName + "는 시작 일시(비우면 지금) 이후여야 합니다.");
        }
        return new Period(start, end);
    }

    /** A required end alone (changing only the end). */
    public Instant end(String endsAt, String endName) {
        return time(endsAt, "endsAt", endName + "를 입력하세요.");
    }

    private Instant time(String value, String field, String message) {
        return displayTime.fromInput(value).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, field, message));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
