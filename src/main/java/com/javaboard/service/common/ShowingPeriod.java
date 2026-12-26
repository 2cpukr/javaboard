package com.javaboard.service.common;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDateTime;

/** When something is shown on the site (banners, popups): from {@code startsAt} until {@code endsAt}, each null when open. */
public record ShowingPeriod(Instant startsAt, Instant endsAt) {

    /** The period an administrator entered in the service time zone; refused when it does not end after it starts. */
    public static ShowingPeriod of(LocalDateTime startsAt, LocalDateTime endsAt, DisplayTime displayTime) {
        var period = new ShowingPeriod(displayTime.toInstant(startsAt), displayTime.toInstant(endsAt));
        if (period.startsAt != null && period.endsAt != null && !period.endsAt.isAfter(period.startsAt)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", "끝나는 때는 시작하는 때보다 뒤여야 합니다.");
        }
        return period;
    }
}
