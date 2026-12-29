package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.LinkBox;

import java.util.List;

/**
 * What a post's links lead to (the link summary module provides it), so the board module shows them without knowing
 * where they come from.
 */
public interface PostLinks {

    /** The summaries to show under the post's links; empty when there are none. */
    List<LinkBox> of(Board board, Article article);
}
