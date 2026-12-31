package com.javaboard.repository.attacklog;

import java.time.Instant;

/** One client address's requests over a period of days; {@code newestId} is its newest row, which stands for the address. */
public record AttackTotal(Long newestId, String ipAddress, Long hits, Instant firstSeenAt, Instant lastSeenAt) {
}
