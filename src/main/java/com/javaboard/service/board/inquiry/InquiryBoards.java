package com.javaboard.service.board.inquiry;

import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The boards whose posts are questions to their managers ({@code BoardSkin.waitingPath}: 1:1 문의, 상담 문의), from what
 * is kept in memory about boards.
 */
@Component
class InquiryBoards {

    private final BoardDirectory boards;
    private final BoardSkins skins;

    InquiryBoards(BoardDirectory boards, BoardSkins skins) {
        this.boards = boards;
        this.skins = skins;
    }

    /** The open ones, in display order. */
    List<BoardEntry> open() {
        return boards.all().stream().filter(BoardEntry::open).filter(board -> waitingPath(board) != null).toList();
    }

    boolean contains(Long boardId) {
        return boards.byId(boardId).filter(board -> waitingPath(board) != null).isPresent();
    }

    /** Where the board's managers see the questions waiting for an answer; {@code null} for a board without questions. */
    String waitingPath(BoardEntry board) {
        return skins.of(board.skin()).waitingPath("/boards/" + board.code());
    }
}
