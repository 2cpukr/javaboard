package com.javaboard.repository.board;

/**
 * A post a search found and the board it is on. A post keeps its board for good (a move makes a new post), so what is
 * kept of a search can be read again from those boards' partitions alone.
 */
public record FoundPost(Long id, Long boardId) {
}
