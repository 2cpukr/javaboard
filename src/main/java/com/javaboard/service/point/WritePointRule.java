package com.javaboard.service.point;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;

import java.util.OptionalInt;

/** Another score for writing some posts than the board's own (e.g. a closed trade put up again); the first that answers counts. */
public interface WritePointRule {

    /**
     * The points for the post this form wrote, negative to take them; empty for the board's own.
     *
     * @param write the board's score for a new post
     */
    OptionalInt points(Board board, ArticleForm form, int write);
}
