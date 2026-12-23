package com.javaboard.dto.point;

/**
 * One point history row as shown.
 *
 * @param member    who it belongs to (admin list only, masked)
 * @param named     whether {@code member} is a nickname (not someone gone)
 * @param board     the board it happened on, or {@code null}
 * @param expiresAt when what is left of it expires, or {@code null}
 */
public record PointHistoryView(Long id, String time, String member, boolean named, String board, String type, String description,
                               long delta, long balanceAfter, String expiresAt, boolean expired) {
}
