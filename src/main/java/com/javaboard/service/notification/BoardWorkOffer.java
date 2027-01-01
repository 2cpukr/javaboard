package com.javaboard.service.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.service.board.ManagedBoards;
import org.springframework.stereotype.Component;

/** Board work is told only to members who manage a board, not to the top administrator (BoardManagers), who has the admin screens. */
@Component
class BoardWorkOffer implements NotificationGroupOffer {

    private final ManagedBoards managedBoards;

    BoardWorkOffer(ManagedBoards managedBoards) {
        this.managedBoards = managedBoards;
    }

    @Override
    public NotificationGroup group() {
        return NotificationGroup.BOARD_WORK;
    }

    @Override
    public boolean offeredTo(Long memberId) {
        var boards = managedBoards.of(memberId);
        return boards != null && !boards.isEmpty();
    }
}
