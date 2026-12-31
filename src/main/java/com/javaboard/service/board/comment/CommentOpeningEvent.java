package com.javaboard.service.board.comment;

/**
 * Published by {@link CommentService#markSecret} in its transaction before an author, no moderator, makes their secret
 * comment public again. A listener that keeps it closed refuses with a {@code BusinessException}.
 */
public record CommentOpeningEvent(Long commentId) {
}
