package com.javaboard.service.board.comment;

/** Published by {@link CommentService} in its transaction once a comment's text or secret mark changed. */
public record CommentChangedEvent(Long boardId, Long articleId, Long commentId) {
}
