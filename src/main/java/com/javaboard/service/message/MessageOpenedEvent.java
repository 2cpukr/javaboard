package com.javaboard.service.message;

/** The receiver opened a message they received (published in the reading transaction); {@code fromSite}: the site sent it. */
public record MessageOpenedEvent(Long messageId, Long receiverId, boolean fromSite) {
}
