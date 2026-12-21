package com.javaboard.service.board;

import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.wordfilter.ClosedTextReaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Predicate;

/** Closed posts are read by those who manage their board ({@link ManagedBoards}), super administrators everywhere. */
@Component
class ManagedClosedTexts implements ClosedTextReaders {

    private final CurrentAdmin currentAdmin;
    private final ManagedBoards managed;

    ManagedClosedTexts(CurrentAdmin currentAdmin, ManagedBoards managed) {
        this.currentAdmin = currentAdmin;
        this.managed = managed;
    }

    @Override
    @Transactional(readOnly = true)
    public Predicate<Long> ofCurrentAdmin() {
        var boards = managed.of(currentAdmin.require().getUser().getId());
        return boardId -> boards == null || boards.contains(boardId);
    }
}
