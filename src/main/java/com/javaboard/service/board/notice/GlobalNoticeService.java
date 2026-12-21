package com.javaboard.service.board.notice;

import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.InputPeriods;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Group and site-wide notices (그룹·전체 공지): a first post shown on the other boards of its group (by the group's
 * managers) or on every board (by administrators: a top administrator's on every board, another's on the boards they
 * manage, {@link ManagedBoards}), from a start (blank: at once) until an end (blank: no end), or no longer
 * ({@code scope} null). Not an edit, so the post's change time stays.
 */
@Service
public class GlobalNoticeService {

    private final ArticleRepository articles;
    private final ArticleQueryService query;
    private final MemberRecords users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final InputPeriods periods;

    public GlobalNoticeService(ArticleRepository articles, ArticleQueryService query, MemberRecords users,
                               AuditRecorder auditRecorder, ApplicationEventPublisher events, InputPeriods periods) {
        this.articles = articles;
        this.query = query;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
        this.periods = periods;
    }

    /**
     * Sets the post's notice scope and period ({@code startsAt}, {@code endsAt}: datetime-local values in the service
     * time zone) when {@code allowed} (the visitor's {@link BoardAccess#noticeScopes}) has the scope, or any for none.
     */
    @Transactional
    public void mark(Board board, Long id, Long memberId, NoticeScope scope, String startsAt, String endsAt,
                     Set<NoticeScope> allowed) {
        BoardAccess.require(scope == null ? !allowed.isEmpty() : allowed.contains(scope),
                scope == NoticeScope.SITE ? "관리자만 전체 공지를 정할 수 있습니다."
                        : "게시판 그룹 관리자와 관리자만 그룹 공지를 정할 수 있습니다.");
        var article = query.head(board, id);
        BoardAccess.require(article.isFirstPost(), "답글은 그룹·전체 공지로 정할 수 없습니다.");
        var period = scope == null ? new InputPeriods.Period(null, null) : periods.optional(startsAt, endsAt);
        articles.markWideNotice(board.getId(), id, scope, period.startsAt(), period.endsAt(), scope == null ? null : memberId);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        var who = users.find(memberId)
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "회원만 공지를 정할 수 있습니다."));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_GLOBAL_NOTICE, who, board.getId(), id,
                "board=" + board.getCode() + ", scope=" + (scope == null ? "NONE" : scope.name()));
    }
}
