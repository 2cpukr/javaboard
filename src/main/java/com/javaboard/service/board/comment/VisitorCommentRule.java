package com.javaboard.service.board.comment;

import com.javaboard.domain.board.Board;

/**
 * A module that keeps some posts' comments for signed-in members, also where the board lets everyone read (a post in a
 * member's 내 글 모음). Visitors are told how many there are and asked to sign in ({@link VisitorComments}).
 */
@FunctionalInterface
public interface VisitorCommentRule {

    boolean hides(Board board, Long articleId);
}
