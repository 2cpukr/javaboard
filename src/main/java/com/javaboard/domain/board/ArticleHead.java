package com.javaboard.domain.board;

import java.time.Instant;

/**
 * What a list row shows of a post: everything but its text. Both the whole post ({@link Article}) and the list's
 * read-only view of it ({@link ArticleSummary}, which never reads the text) give these, so the same code draws a row
 * from either.
 */
public interface ArticleHead {

    Long getId();

    Board getBoard();

    /** The author's user id, {@code null} once the author is purged (or a visitor's post). */
    Long getAuthorId();

    String getTitle();

    int getDepth();

    /** The thread it is in ({@code thread_no}); one number for a first post and its replies. */
    Long getThreadNo();

    boolean isNotice();

    String getReplyPath();

    boolean isSecret();

    /** A secret post that who commented on it still sees ({@code SecretReaders}). */
    boolean isSecretShared();

    /** The values its board skin keeps; empty values when none. */
    ArticleExtras getExtras();

    /** Its category ({@link BoardCategory}), {@code null} for none. */
    Long getCategoryId();

    int getViewCount();

    int getRecommendCount();

    int getDisrecommendCount();

    /** Comments that are not deleted. */
    int getCommentCount();

    /** Who closed its comments, {@code null} while they are open. */
    CommentsClosed getCommentsClosed();

    Instant getCreatedAt();

    default boolean isWrittenBy(Long userId) {
        return userId != null && userId.equals(getAuthorId());
    }
}
