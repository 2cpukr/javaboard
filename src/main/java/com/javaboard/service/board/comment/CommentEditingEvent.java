package com.javaboard.service.board.comment;

/**
 * Published by {@link CommentService} in its transaction before an author changes their comment: its text, photo or video,
 * or (no moderator) makes it secret. A listener that keeps it as it is refuses with a {@code BusinessException}.
 */
public record CommentEditingEvent(Long commentId) {
}
