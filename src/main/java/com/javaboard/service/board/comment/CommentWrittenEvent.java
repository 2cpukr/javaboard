package com.javaboard.service.board.comment;

import java.time.Instant;

/**
 * A comment was written on a post (published in the writing transaction, e.g. for notifications).
 *
 * @param articleAuthorId the post's author, or {@code null} once purged
 * @param parentAuthorId  for a reply, the author of the comment it answers (or {@code null}); {@code null} otherwise
 * @param reply           it answers another comment
 * @param authorId        who wrote it, or {@code null} for the site itself ({@link SiteCommentWriter})
 * @param articleCreatedAt when the post was written (points for comments on old posts)
 */
public record CommentWrittenEvent(Long boardId, Long commentId, String boardCode, Long articleId, Long articleAuthorId, boolean reply,
                                  Long parentAuthorId, Long authorId, String content, Instant articleCreatedAt) {
}
