package com.javaboard.dto.errorlog;

/**
 * The requests for addresses without a page from one client address in a month, for administrators.
 *
 * @param ipAddress masked (the whole one: {@code LogPersonal})
 * @param blocked whether an IP block covers the address now
 */
public record NotFoundView(Long id, String ipAddress, long hits, String lastPath, String userAgent, String firstSeen,
                           String lastSeen, boolean blocked) {
}
