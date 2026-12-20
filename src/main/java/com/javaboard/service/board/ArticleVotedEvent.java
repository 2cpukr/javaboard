package com.javaboard.service.board;

import com.javaboard.domain.board.VoteType;

/**
 * A member's vote on a post changed, in the vote's transaction ({@link ArticleVoteService}): {@code before} and
 * {@code after} are the member's vote before and after ({@code null} for none). {@code authorId} is {@code null} for
 * a post without an account (a visitor's).
 */
public record ArticleVotedEvent(Long boardId, Long articleId, Long authorId, Long voterId, VoteType before,
                                VoteType after) {
}
