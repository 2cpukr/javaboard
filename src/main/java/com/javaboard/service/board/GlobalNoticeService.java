package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Site-wide notices (전체 공지): an administrator account makes a first post a notice on every board that shows them
 * ({@link GlobalNotices}), or no longer. Not an edit, so the post's change time stays.
 */
@Service
public class GlobalNoticeService {

    private final ArticleRepository articles;
    private final ArticleQueryService query;
    private final UserRepository users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public GlobalNoticeService(ArticleRepository articles, ArticleQueryService query, UserRepository users,
                               AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.articles = articles;
        this.query = query;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    @Transactional
    public void mark(Board board, Long id, Long administratorId, boolean notice, boolean administrator) {
        BoardAccess.require(administrator, "관리자만 전체 공지를 정할 수 있습니다.");
        var article = query.find(board, id);
        BoardAccess.require(article.isFirstPost(), "답글은 전체 공지로 정할 수 없습니다.");
        articles.markGlobalNotice(id, notice);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        var who = users.findById(administratorId)
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "관리자만 전체 공지를 정할 수 있습니다."));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_GLOBAL_NOTICE, who, board.getId(), id,
                "board=" + board.getCode() + ", global_notice=" + notice);
    }
}
