package com.javaboard.repository.board;

import java.time.Instant;

/**
 * A post's or comment's text with what the banned-word search shows for it: the post's id and title, its board, and
 * (for a comment) the comment's id. {@code id} is the row read (the post's or the comment's).
 */
public record PostText(Long id, String text, Long articleId, String title, String boardCode, String boardName,
                       Instant createdAt) {
}
