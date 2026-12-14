package com.javaboard.repository.board;

import com.javaboard.domain.board.ListScope;

/**
 * What menus and permission lookups need of a board, without its settings (see {@code BoardDirectory}).
 *
 * @param open whether the board and its group are both active
 */
public record BoardEntry(Long id, String code, String name, ListScope listScope, boolean open, Long groupId,
                         String groupName) {

    public BoardEntry(Long id, String code, String name, ListScope listScope, Boolean active, Long groupId,
                      String groupName, Boolean groupActive) {
        this(id, code, name, listScope, Boolean.TRUE.equals(active) && Boolean.TRUE.equals(groupActive), groupId,
                groupName);
    }
}
