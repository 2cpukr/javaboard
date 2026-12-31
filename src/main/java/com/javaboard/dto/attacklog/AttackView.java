package com.javaboard.dto.attacklog;

import java.util.List;

/**
 * What one client address tried over a period, for administrators.
 *
 * @param ipAddress masked (the whole one: {@code LogPersonal})
 * @param blocked   whether an IP block covers the address now
 */
public record AttackView(Long id, String ipAddress, long hits, List<Tried> tried, String userAgent, String firstSeen,
                         String lastSeen, boolean blocked) {

    /** One kind of attack: its name, how many requests, the last of them. */
    public record Tried(String label, long hits, String lastRequest) {
    }
}
