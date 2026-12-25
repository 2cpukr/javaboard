package com.javaboard.dto.board;

import java.util.List;

/** A board group with the boards the viewer may read, for the sidebar menu, the home page and a board's tabs. */
public record BoardMenu(Long groupId, String groupName, List<Item> boards) {

    /** {@code everyPost}: the board lists every member's posts (not only one's own, like a 1:1 문의 board). */
    public record Item(Long id, String code, String name, boolean everyPost) {
    }

    /** The group without that board. */
    public BoardMenu without(Long boardId) {
        return new BoardMenu(groupId, groupName, boards.stream().filter(board -> !board.id().equals(boardId)).toList());
    }
}
