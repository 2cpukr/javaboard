package com.javaboard.dto.errorlog;

/**
 * The requests of one client address in a list of "오류 기록" (404 or 403) over a period, for administrators.
 *
 * @param ipAddress masked (the whole one: {@code LogPersonal})
 * @param blocked whether an IP block covers the address now
 */
public record NotFoundView(Long id, String ipAddress, long hits, String lastPath, String userAgent, String firstSeen,
                           String lastSeen, boolean blocked) {
}
