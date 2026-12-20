package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardNoticePage;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators' notices (게시판 관리 → 공지, menu {@value BoardAdminService#MENU}): a board's list as members see it,
 * inactive boards included, marking a first post as a notice or no longer, and making any post secret or not
 * (비밀글, also as discipline whatever the board's setting). Members with the board's MANAGE do
 * the same on the post ({@link ArticleService#markNotice}), and so may administrator accounts signed in to the site.
 */
@Service
public class ArticleNoticeAdminService {

    private final BoardRepository boards;
    private final ArticleQueryService query;
    private final AuditRecorder auditRecorder;
    private final ArticleRepository articles;

    private final ApplicationEventPublisher events;

    public ArticleNoticeAdminService(BoardRepository boards, ArticleQueryService query, AuditRecorder auditRecorder,
                                     ArticleRepository articles, ApplicationEventPublisher events) {
        this.events = events;
        this.articles = articles;
        this.boards = boards;
        this.query = query;
        this.auditRecorder = auditRecorder;
    }

    /** One page of the board's list: its notices, then its posts (all of them while searching). */
    @Transactional(readOnly = true)
    public BoardNoticePage page(Long boardId, int page, ArticleSearch search) {
        var board = find(boardId);
        return new BoardNoticePage(BoardSummary.of(board), query.list(board, page, search, null, true));
    }

    /**
     * Marks a first post as a notice ({@code true}) or no longer; recorded as {@code BOARD_NOTICE_UPDATE}. Not an edit,
     * so the post's change time stays.
     */
    @Transactional
    public boolean mark(Long boardId, Long articleId, boolean notice) {
        var board = find(boardId);
        var article = query.head(board, articleId);
        if (!article.isFirstPost()) {
            throw new BusinessException(HttpStatus.CONFLICT, "답글은 공지로 정할 수 없습니다.");
        }
        articles.markNotice(articleId, notice);
        events.publishEvent(new ArticleFlagsChangedEvent(boardId, articleId));
        auditRecorder.recordAdminAction(AuditAction.BOARD_NOTICE_UPDATE, String.valueOf(articleId),
                "board=" + board.getCode() + ", notice=" + notice);
        return notice;
    }

    /**
     * Makes a post secret ({@code true}) or not; recorded as {@code BOARD_SECRET_UPDATE}. Not an edit, so the post's
     * change time stays.
     */
    @Transactional
    public boolean markSecret(Long boardId, Long articleId, boolean secret) {
        var board = find(boardId);
        query.head(board, articleId);
        articles.markSecret(articleId, secret);
        events.publishEvent(new ArticleFlagsChangedEvent(boardId, articleId));
        auditRecorder.recordAdminAction(AuditAction.BOARD_SECRET_UPDATE, String.valueOf(articleId),
                "board=" + board.getCode() + ", secret=" + secret);
        return secret;
    }

    private Board find(Long id) {
        return boards.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
    }
}
