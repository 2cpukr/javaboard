package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleHead;

/**
 * A module that covers posts for a reader (the page keeps the title, a notice stands in for the text) says here which:
 * {@link ArticleReading} then opens the page without charging for what the reader does not get to see.
 */
@FunctionalInterface
public interface CoveredPosts {

    /** Whether {@code readerId} ({@code null} for a visitor) sees the post covered. */
    boolean covers(Long readerId, ArticleHead post);
}
