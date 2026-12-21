package com.javaboard.service.point.gift;

/**
 * A member gave another member points ({@link PointGiftService}), published in the gift's transaction (e.g. for the
 * receiver's notification).
 *
 * @param historyId the receiver's point history entry
 */
public record PointGiftedEvent(Long giverId, Long receiverId, Long historyId, long points) {
}
