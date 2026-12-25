package com.javaboard.service.board.comment;

/**
 * Published by {@link CommentService#delete} in its transaction just before a comment is deleted, after the board's
 * own checks.
 *
 * @param authorId the comment's author, or {@code null} once purged
 * @param memberId who deletes it
 * @param byAuthor whether the comment's own author deletes it (otherwise a board manager)
 */
public record CommentDeletingEvent(Long boardId, Long articleId, Long commentId, Long authorId, Long memberId,
                                   boolean byAuthor) {
}
