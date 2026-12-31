package com.javaboard.service.board;

import com.javaboard.service.audit.AuditTargetName;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** The board an administrator changed, by its group and name on the audit log screen. */
@Component
class BoardAuditTarget implements AuditTargetName {

    private final BoardDirectory boards;

    BoardAuditTarget(BoardDirectory boards) {
        this.boards = boards;
    }

    @Override
    public String type() {
        return "BOARD";
    }

    @Override
    public Optional<String> name(String targetId) {
        return AuditTargetName.number(targetId).map(id -> boards.labels().get(id));
    }
}
