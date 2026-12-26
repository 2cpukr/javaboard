package com.javaboard.service.board.text;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.board.BoardWriteTexts;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardCopyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A board's write template and post notice for administrators (V45): read and saved together, audited
 * {@code BOARD_WRITE_TEXTS_UPDATE} with their lengths only. Switching a part on needs its text (400).
 */
@Service
public class BoardWriteTextService {

    private final BoardRepository boards;
    private final AuditRecorder auditRecorder;

    public BoardWriteTextService(BoardRepository boards, AuditRecorder auditRecorder) {
        this.boards = boards;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public BoardWriteTexts find(Long boardId) {
        return view(board(boardId));
    }

    @Transactional
    public BoardWriteTexts save(Long boardId, BoardWriteTexts request) {
        var board = board(boardId);
        var template = text(request.template());
        var notice = text(request.notice());
        if (request.templateEnabled() && template == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "template", "글쓰기 양식을 입력하세요.");
        }
        if (request.noticePosition() != PostNoticePosition.NONE && notice == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "notice", "안내문을 입력하세요.");
        }
        board.useWriteTexts(template, request.templateEnabled(), notice, request.noticePosition());
        auditRecorder.recordAdminAction(AuditAction.BOARD_WRITE_TEXTS_UPDATE, String.valueOf(boardId),
                "template=" + (request.templateEnabled() ? "on" : "off") + ", templateLength=" + length(template)
                        + ", notice=" + request.noticePosition() + ", noticeLength=" + length(notice));
        return view(board);
    }

    @EventListener
    public void onBoardCopy(BoardCopyEvent event) {
        if (event.copy().writeTexts()) {
            save(event.boardId(), find(event.copy().from()));
        }
    }

    private static BoardWriteTexts view(Board board) {
        return new BoardWriteTexts(board.getWriteTemplate(), board.isWriteTemplateEnabled(), board.getPostNotice(),
                board.getPostNoticePosition());
    }

    /** Line breaks kept as {@code \n}, trailing spaces of the whole text dropped; {@code null} for nothing. */
    static String text(String value) {
        if (value == null) {
            return null;
        }
        var text = value.replace("\r\n", "\n").replace('\r', '\n').stripTrailing();
        return text.isBlank() ? null : text;
    }

    private static int length(String text) {
        return text == null ? 0 : text.length();
    }

    private Board board(Long boardId) {
        return boards.findById(boardId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
    }
}
