package com.javaboard.service.board;

/**
 * Published by {@link ArticleReading} in its transaction when a post (its page or one of its files) is opened, after
 * the board's own checks, so other modules can charge for it or refuse it (throw a {@code BusinessException}).
 *
 * @param readerId the member opening it, or {@code null} for a visitor
 * @param exempt   whether the reader is the post's author, a board manager or an administrator, or sees it covered ({@link CoveredPosts})
 */
public record ArticleOpeningEvent(Long boardId, Long articleId, Long readerId, boolean exempt) {
}
