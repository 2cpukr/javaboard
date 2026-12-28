package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleExtras;
import com.javaboard.domain.board.Board;

/**
 * Published by {@link SkinFields} in the post's transaction once the skin's fields typed in the form are on a post, with
 * what the post had {@code before}; a listener refuses them with a {@code BusinessException}, which undoes the post too.
 */
public record SkinFieldsSavedEvent(Board board, Article article, ArticleExtras before) {
}
