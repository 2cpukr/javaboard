package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The order of board groups, and of the boards in each group, set with the ▲▼ on the 게시판 그룹 screen (there is no
 * number to type). New groups and boards go to the end ({@code nextSortOrder}); a board moved to another group goes to
 * its end. Each move is audited in the same transaction.
 */
@Service
public class BoardOrderService {

    private final BoardGroupRepository groups;
    private final BoardRepository boards;
    private final AuditRecorder auditRecorder;

    public BoardOrderService(BoardGroupRepository groups, BoardRepository boards, AuditRecorder auditRecorder) {
        this.groups = groups;
        this.boards = boards;
        this.auditRecorder = auditRecorder;
    }

    /** One place up or down among the groups; false when it is already at that end. */
    @Transactional
    public boolean moveGroup(Long groupId, MoveDirection direction) {
        var group = groups.findById(groupId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판 그룹을 찾을 수 없습니다."));
        boolean moved = direction.move(groups.findAllByOrderBySortOrderAscIdAsc(), group, BoardGroup::place);
        if (moved) {
            auditRecorder.recordAdminAction(AuditAction.BOARD_GROUP_PLACE, String.valueOf(groupId));
        }
        return moved;
    }

    /** One place up or down among the boards of its group; false when it is already at that end. */
    @Transactional
    public boolean moveBoard(Long boardId, MoveDirection direction) {
        var board = boards.findById(boardId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
        boolean moved = direction.move(boards.findByGroup_IdOrderBySortOrderAscIdAsc(board.getGroup().getId()), board,
                Board::place);
        if (moved) {
            auditRecorder.recordAdminAction(AuditAction.BOARD_PLACE, String.valueOf(boardId));
        }
        return moved;
    }
}
