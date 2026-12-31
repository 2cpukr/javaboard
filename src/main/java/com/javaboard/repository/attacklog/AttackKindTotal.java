package com.javaboard.repository.attacklog;

/** One client address's requests of one kind over a period of days; {@code newestId} is the row of the newest day. */
public record AttackKindTotal(Long newestId, String ipAddress, Long hits) {
}
