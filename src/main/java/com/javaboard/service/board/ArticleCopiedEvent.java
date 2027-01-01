package com.javaboard.service.board;

import com.javaboard.domain.board.Board;

/**
 * A board manager copied a post ({@code sourceId}) to {@code target} as the new post {@code copyId} (also the first
 * step of a move), published in the same transaction: each module copies what it keeps for the post (files, editor
 * images, a poll) onto the copy. On a move ({@code move}) the original is deleted right after, so what only one post
 * may have (its popular post entry) moves to the copy. {@code sourceBoardId} is the original's board.
 */
public record ArticleCopiedEvent(Long sourceId, Board target, Long copyId, boolean move, Long sourceBoardId) {
}
