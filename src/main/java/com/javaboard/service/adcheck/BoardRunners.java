package com.javaboard.service.adcheck;

import com.javaboard.service.admin.AdministratorKeys;
import com.javaboard.service.board.BoardManagers;
import org.springframework.stereotype.Component;

/** Administrators and a board's managers: what they write is not looked at. */
@Component
class BoardRunners {

    private final AdministratorKeys administrators;
    private final BoardManagers managers;

    BoardRunners(AdministratorKeys administrators, BoardManagers managers) {
        this.administrators = administrators;
        this.managers = managers;
    }

    boolean include(Long boardId, Long authorId) {
        return administrators.isAdministrator(authorId) || managers.of(boardId).contains(authorId);
    }
}
