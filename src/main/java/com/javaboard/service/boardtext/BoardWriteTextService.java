package com.javaboard.service.boardtext;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.board.BoardWriteTexts;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardCopyEvent;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RichDocuments;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A board's write template and post notice for administrators (V45): read and saved together, audited
 * {@code BOARD_WRITE_TEXTS_UPDATE} with their lengths only. Switching a part on needs its text (400). One written in the
 * web editor (V223) keeps its document, checked like a post's and without pictures, and the text it holds.
 */
@Service
public class BoardWriteTextService {

    private final BoardRepository boards;
    private final AuditRecorder auditRecorder;
    private final RichDocuments documents;
    private final EditorFeatures features;

    public BoardWriteTextService(BoardRepository boards, AuditRecorder auditRecorder, RichDocuments documents,
                                 EditorFeatures features) {
        this.boards = boards;
        this.auditRecorder = auditRecorder;
        this.documents = documents;
        this.features = features;
    }

    @Transactional(readOnly = true)
    public BoardWriteTexts find(Long boardId) {
        return view(board(boardId));
    }

    /** The empty web editor both are written in: the features allowed now, without pictures. */
    @Transactional(readOnly = true)
    public EditorFormView editor() {
        return features.formWithoutImages("/admin/boards");
    }

    @Transactional
    public BoardWriteTexts save(Long boardId, BoardWriteTexts request) {
        var board = board(boardId);
        var template = written("template", "글쓰기 양식", request.template(), request.templateDoc(), BoardWriteTexts.TEMPLATE_MAX);
        var notice = written("notice", "안내문", request.notice(), request.noticeDoc(), BoardWriteTexts.NOTICE_MAX);
        if (request.templateEnabled() && template.text() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "template", "글쓰기 양식을 입력하세요.");
        }
        if (request.noticePosition() != PostNoticePosition.NONE && notice.text() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "notice", "안내문을 입력하세요.");
        }
        board.useWriteTexts(template.text(), template.doc(), request.templateEnabled(), notice.text(), notice.doc(),
                request.noticePosition());
        auditRecorder.recordAdminAction(AuditAction.BOARD_WRITE_TEXTS_UPDATE, String.valueOf(boardId),
                "template=" + (request.templateEnabled() ? "on" : "off") + ", templateLength=" + length(template.text())
                        + ", notice=" + request.noticePosition() + ", noticeLength=" + length(notice.text()));
        return view(board);
    }

    @EventListener
    public void onBoardCopy(BoardCopyEvent event) {
        if (event.copy().writeTexts()) {
            save(event.boardId(), find(event.copy().from()));
        }
    }

    private static BoardWriteTexts view(Board board) {
        return new BoardWriteTexts(board.getWriteTemplate(), board.getWriteTemplateDoc(), board.isWriteTemplateEnabled(),
                board.getPostNotice(), board.getPostNoticeDoc(), board.getPostNoticePosition());
    }

    /** What is kept of one: its text and, when it was written in the web editor, its document. */
    private record Written(String text, String doc) {
    }

    private Written written(String field, String name, String text, String doc, int max) {
        if (doc == null || doc.isBlank()) {
            return new Written(text(text), null);
        }
        var checked = check(field, doc);
        if (!checked.images().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, name + "에는 이미지를 넣을 수 없습니다.");
        }
        if (checked.text().length() > max) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, name + "은 " + max + "자 이하로 입력하세요.");
        }
        return checked.text().isBlank() ? new Written(null, null) : new Written(checked.text(), checked.json());
    }

    private RichDocuments.Checked check(String field, String doc) {
        try {
            return documents.check(doc);
        } catch (BusinessException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, e.getMessage());
        }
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
