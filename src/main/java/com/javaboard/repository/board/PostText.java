package com.javaboard.repository.board;

import com.javaboard.domain.board.ListScope;

import java.time.Instant;

/**
 * A post's or comment's text with what the banned-word search shows for it: the post's id and title, its board, and
 * (for a comment) the comment's id. {@code id} is the row read (the post's or the comment's). {@code secret} tells a
 * secret post or comment, and {@code listScope} a board where members see only their own posts.
 */
public record PostText(Long id, String text, Long articleId, String title, String boardCode, String boardName,
                       Instant createdAt, Long boardId, boolean secret, ListScope listScope) {

    /** Whether only the author and the board's managers may read it (a secret post or comment, a 1:1 inquiry). */
    public boolean closed() {
        return secret || listScope == ListScope.OWN;
    }
}
