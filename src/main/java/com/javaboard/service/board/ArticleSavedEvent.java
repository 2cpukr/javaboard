package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;

/**
 * Published by {@link ArticleService} in its transaction once a post was written, replied or edited (after the board's
 * own checks), so other modules can save what came with the form (attachments) or refuse it with a
 * {@code BusinessException}, which undoes the post too. The listener that sets the post's text from its document (the
 * editor) runs at {@link #TEXT_ORDER}; listeners that read the text run after it.
 *
 * @param created whether the post is new (written or replied) rather than edited
 */
public record ArticleSavedEvent(Board board, Long articleId, Long memberId, ArticleForm form, boolean created) {

    /** The order of the listener that sets a saved post's text; listeners reading the text use a later order. */
    public static final int TEXT_ORDER = 50;
}
