package com.javaboard.service.board.comment;

/**
 * What others may read of a comment changed: its author edited it, or it was made secret or public again. Published by
 * {@link CommentService} in its transaction, for what keeps the start of a comment's text (its notifications) or what
 * a search of its board found.
 *
 * @param content the comment's text now, {@link com.javaboard.service.board.SecretAccess#HIDDEN_COMMENT} while secret
 */
public record CommentTextChangedEvent(Long boardId, Long commentId, String content) {
}
