package com.javaboard.service.board;

import java.util.Set;

/**
 * A module that changes something when a post is opened (points taken or given, {@link ArticleOpeningEvent}) says here
 * on which boards it does. A browser fetching a post before its reader clicked must change nothing, so posts of those
 * boards are not handed out ahead of the click ({@code PostReader.fetchableAhead}).
 */
@FunctionalInterface
public interface OpeningCharge {

    boolean chargesOn(Long boardId);

    /**
     * The points that opening this post for its page would take from {@code readerId} now ({@code null} for a visitor):
     * 0 when it takes nothing, gives some or was paid before. Not for a reader who is exempt ({@link ArticleOpeningEvent}).
     */
    default long price(Long boardId, Long articleId, Long readerId) {
        return 0;
    }

    /** The boards whose posts a visitor may not open because opening takes points (the sitemap leaves them out). */
    default Set<Long> closedToVisitors() {
        return Set.of();
    }
}
