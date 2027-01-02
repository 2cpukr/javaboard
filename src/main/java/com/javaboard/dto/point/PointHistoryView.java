package com.javaboard.dto.point;

/**
 * One point history row as shown.
 *
 * @param member    who it belongs to (admin list only, masked unless opened)
 * @param named     whether {@code member} is a masked nickname (not opened or someone gone)
 * @param grantedTo the member's id when an administrator gave or took these points (it can be undone), else {@code null}
 * @param board     the board it happened on, or {@code null}
 * @param expiresAt when what is left of it expires, or {@code null}
 */
public record PointHistoryView(Long id, String time, String member, boolean named, Long grantedTo, String board, String type, String description,
                               long delta, long balanceAfter, String expiresAt, boolean expired) {
}
