package com.javaboard.service.attachment;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The size of one attached file of a board as its dialog takes it: at most the site's own limit of one file
 * ({@link AttachmentLimits}), since nothing larger is ever accepted. A size that stays as it was passes even when the
 * site's limit went below it, so the board's other settings can still be saved.
 */
@Component
public class BoardFileSizes {

    private final BoardRepository boards;
    private final AttachmentLimits limits;

    public BoardFileSizes(BoardRepository boards, AttachmentLimits limits) {
        this.boards = boards;
        this.limits = limits;
    }

    /** 400 when the size is over the site's limit; {@code boardId}: the board as it is, null for a new one. */
    @Transactional(readOnly = true)
    public void require(Long boardId, BoardRequest request) {
        int most = limits.serverMaxMb();
        int wanted = request.attachmentMaxMb();
        if (wanted > most && wanted != now(boardId).maxKb() / 1024) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "attachmentMaxMb", "파일 크기는 1~" + most + "MB여야 합니다."
                    + (most < BoardRequest.MAX_FILE_MB
                    ? " 더 크게 하려면 사이트 설정의 첨부·이미지에서 '파일 1개'를 먼저 늘리세요." : ""));
        }
    }

    private BoardAttachments now(Long boardId) {
        return boardId == null ? BoardAttachments.OFF
                : boards.findById(boardId).map(Board::getAttachments).orElse(BoardAttachments.OFF);
    }

    /** 400 for a size no site can take. A settings file may hold more than this site's limit: its own may come with it. */
    public static void requirePossible(BoardRequest request) {
        if (request.attachmentMaxMb() > BoardRequest.MAX_FILE_MB) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "attachmentMaxMb",
                    "파일 크기는 1~" + BoardRequest.MAX_FILE_MB + "MB여야 합니다.");
        }
    }
}
