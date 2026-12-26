package com.javaboard.service.board;

import com.javaboard.dto.board.BoardCopyRequest;

/**
 * Published by {@link BoardAdminService} in its transaction once a board that takes settings from another one
 * ({@code copy}) is saved: each module copies its own part, so the board gets all of them or is not saved.
 */
public record BoardCopyEvent(Long boardId, BoardCopyRequest copy) {
}
