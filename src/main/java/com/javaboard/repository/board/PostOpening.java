package com.javaboard.repository.board;

import java.time.Instant;

/** How a post's text begins, cut to the length asked for, and when it was written. */
public record PostOpening(Long id, String text, Instant createdAt) {
}
