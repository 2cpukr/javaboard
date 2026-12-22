package com.javaboard.service.board;

import org.springframework.security.core.Authentication;

/**
 * Who handles single posts without managing their board: a bean of this type opens a post (reading it and making it or
 * its comments secret, not deleting) to someone the board's rules do not name, e.g. a reported post to those who handle reports.
 */
public interface PostHandler {

    boolean handles(Authentication authentication, Long boardId, Long articleId);
}
