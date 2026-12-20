package com.javaboard.service.message;

/**
 * A message was sent to one receiver (published in the sending transaction, e.g. for notifications). It carries no
 * title or text: the notification and its push only say who sent a message (review 04 S08), the receiver reads the
 * rest in the message box. {@code fromSite}: the site sent it ({@code senderId} is {@code null}).
 */
public record MessageSentEvent(Long messageId, Long senderId, Long receiverId, boolean fromSite) {
}
