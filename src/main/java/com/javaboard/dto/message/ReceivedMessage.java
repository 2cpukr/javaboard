package com.javaboard.dto.message;

/**
 * A message the member received and still keeps, as reporting it needs it.
 *
 * @param senderId who sent it, or {@code null} once they are purged
 */
public record ReceivedMessage(Long id, Long senderId, String title, String content) {
}
