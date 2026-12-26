package com.javaboard.service.common;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.time.Instant;

/**
 * When something is shown on the site (banners, popups): from {@code startsAt} until {@code endsAt}, each null when open.
 * One that does not end after it starts is refused.
 */
public record ShowingPeriod(Instant startsAt, Instant endsAt) {

    public ShowingPeriod {
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endsAt", "끝나는 때는 시작하는 때보다 뒤여야 합니다.");
        }
    }
}
