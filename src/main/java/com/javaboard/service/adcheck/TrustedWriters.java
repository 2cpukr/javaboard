package com.javaboard.service.adcheck;

import com.javaboard.service.admin.AdministratorKeys;
import com.javaboard.service.board.BoardManagers;
import org.springframework.stereotype.Component;

/** Whose posts and comments are not looked at: administrators, the board's managers and {@link LongStandingMembers}. */
@Component
class TrustedWriters {

    private final AdministratorKeys administrators;
    private final BoardManagers managers;
    private final LongStandingMembers longStanding;

    TrustedWriters(AdministratorKeys administrators, BoardManagers managers, LongStandingMembers longStanding) {
        this.longStanding = longStanding;
        this.administrators = administrators;
        this.managers = managers;
    }

    boolean include(Long boardId, Long authorId) {
        return administrators.isAdministrator(authorId) || managers.of(boardId).contains(authorId)
                || longStanding.include(authorId);
    }
}
