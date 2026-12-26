package com.javaboard.domain.common;

import java.time.Instant;

/**
 * Where something shown for a period (banners, popups) stands, for admin lists: past its end (ENDED), whether it is
 * switched on or not, switched off (OFF), not yet shown (SCHEDULED) or shown now (LIVE). A missing start or end leaves
 * that side open.
 */
public enum ShowingStatus {
    LIVE, SCHEDULED, ENDED, OFF;

    public static ShowingStatus of(boolean active, Instant startsAt, Instant endsAt, Instant now) {
        if (endsAt != null && !now.isBefore(endsAt)) {
            return ENDED;
        }
        if (!active) {
            return OFF;
        }
        return startsAt != null && now.isBefore(startsAt) ? SCHEDULED : LIVE;
    }
}
