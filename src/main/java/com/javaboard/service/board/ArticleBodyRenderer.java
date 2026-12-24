package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;

/**
 * Writes the HTML and text of a post written with the web editor (the editor module provides it), so the board module shows
 * such posts without knowing their document format.
 */
public interface ArticleBodyRenderer {

    /** The post's HTML, made by the site from its stored document; {@code null} for a plain text post. */
    String html(Board board, Article article);

    /** The post's plain text without its block quotes; {@code null} for a plain text post. */
    String textOutsideQuotes(Article article);
}
