package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.attachment.AttachmentLimits;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The two file sizes of a board (one attached file, one picture of the web editor) as its dialog takes them: at most the
 * site's own limit of one file ({@link AttachmentLimits}), since nothing larger is ever accepted. A size that stays as
 * it was passes even when the site's limit went below it, so the board's other settings can still be saved.
 */
@Component
public class BoardFileSizes {

    private static final int KB = 1024;

    private final BoardRepository boards;
    private final AttachmentLimits limits;

    public BoardFileSizes(BoardRepository boards, AttachmentLimits limits) {
        this.boards = boards;
        this.limits = limits;
    }

    /** 400 on the field whose size is over the site's limit; {@code boardId}: the board as it is, null for a new one. */
    @Transactional(readOnly = true)
    public void require(Long boardId, BoardRequest request) {
        var board = boardId == null ? null : boards.findById(boardId).orElse(null);
        require("attachmentMaxMb", "파일 크기", request.attachmentMaxMb(), filesOf(board).maxKb() / KB);
        require("editorImageMaxMb", "편집기 사진 크기", request.editorImageMaxMb(), editorOf(board).imageMaxKb() / KB);
    }

    private void require(String field, String name, int megabytes, int now) {
        int most = limits.serverMaxMb();
        if (megabytes > most && megabytes != now) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, name + "는 1~" + most + "MB여야 합니다."
                    + (most < BoardRequest.MAX_FILE_MB
                    ? " 더 크게 하려면 사이트 설정의 첨부·이미지에서 '파일 1개'를 먼저 늘리세요." : ""));
        }
    }

    /** 400 for a size no site can take. A settings file may hold more than this site's limit: its own may come with it. */
    public static void requirePossible(BoardRequest request) {
        if (Math.max(request.attachmentMaxMb(), request.editorImageMaxMb()) > BoardRequest.MAX_FILE_MB) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "파일과 편집기 사진의 크기는 1~" + BoardRequest.MAX_FILE_MB + "MB여야 합니다.");
        }
    }

    private static BoardAttachments filesOf(Board board) {
        return board == null ? BoardAttachments.OFF : board.getAttachments();
    }

    private static BoardEditor editorOf(Board board) {
        return board == null ? BoardEditor.TEXT : board.getEditor();
    }
}
