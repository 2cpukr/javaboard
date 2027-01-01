package com.javaboard.service.board;

import com.javaboard.domain.board.Board;

/**
 * Its author made a secret post public without editing it (비밀글 해제, {@link OwnPosts}; an edit is an
 * {@link ArticleSavedEvent}); published in that transaction, for what leaves secret posts alone. Not when a moderator opens
 * it: they have read it.
 */
public record ArticleOpenedEvent(Board board, Long articleId) {
}
