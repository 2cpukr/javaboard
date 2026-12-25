package com.javaboard.repository.errorlog;

import java.time.Instant;

/**
 * One client address's requests over a period of days.
 *
 * @param newestId the row of its newest day, whose last path and browser are shown and which stands for the address
 */
public record NotFoundTotal(Long newestId, String ipAddress, Long hits, Instant firstSeenAt, Instant lastSeenAt) {
}
