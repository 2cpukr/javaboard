package com.javaboard.service.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * The period of a group or site-wide notice (그룹·전체 공지) as typed in a form: datetime-local values in the service
 * time zone, a blank start for at once and a blank end for no end. Used on the post ({@link GlobalNoticeService}) and on
 * the administrators' notice screen ({@link ArticleNoticeAdminService}).
 */
@Component
public class NoticePeriods {

    /** A notice's start and end, either {@code null}. */
    public record Period(Instant startsAt, Instant endsAt) {
    }

    private final DisplayTime displayTime;

    public NoticePeriods(DisplayTime displayTime) {
        this.displayTime = displayTime;
    }

    /** Reads the typed start and end, refusing (409, on the field) one that is not a date and time or an end not after the start. */
    public Period read(String startsAt, String endsAt) {
        Instant start = time(startsAt, "startsAt", "시작 일시를 올바르게 입력하세요.");
        Instant end = time(endsAt, "endsAt", "끝 일시를 올바르게 입력하세요.");
        if (start != null && end != null && !end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "끝 일시는 시작 일시 뒤여야 합니다.");
        }
        return new Period(start, end);
    }

    /** A blank value is no time (at once, or no end). */
    private Instant time(String value, String field, String message) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return displayTime.fromInput(value)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, field, message));
    }
}
