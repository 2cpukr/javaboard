package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.LinkBox;

import java.util.List;
import java.util.Optional;

/**
 * What a post's links lead to (the link summary module provides it), so the board module shows them without knowing
 * where they come from.
 */
public interface PostLinks {

    /** The summaries to show under the post's links; empty when there are none. */
    List<LinkBox> of(Board board, Article article);

    /**
     * Whether links in a post written on this board now get a summary, so its form says when it comes: the sites whose
     * links get none, those of videos among them, or empty when no link does.
     */
    Optional<List<String>> withoutSummary(Board board);
}
