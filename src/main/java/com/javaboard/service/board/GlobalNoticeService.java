package com.javaboard.service.board;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;

/**
 * Group and site-wide notices (그룹·전체 공지): a first post shown on the other boards of its group (by the group's
 * managers) or on every board (by administrators: a top administrator's on every board, another's on the boards they
 * manage, {@link WideNoticeReach}), from a start (blank: at once) until an end (blank: no end), or no longer
 * ({@code scope} null). Not an edit, so the post's change time stays.
 */
@Service
public class GlobalNoticeService {

    private final ArticleRepository articles;
    private final ArticleQueryService query;
    private final UserRepository users;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final DisplayTime displayTime;

    public GlobalNoticeService(ArticleRepository articles, ArticleQueryService query, UserRepository users,
                               AuditRecorder auditRecorder, ApplicationEventPublisher events, DisplayTime displayTime) {
        this.articles = articles;
        this.query = query;
        this.users = users;
        this.auditRecorder = auditRecorder;
        this.events = events;
        this.displayTime = displayTime;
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
        var article = query.find(board, id);
        BoardAccess.require(article.isFirstPost(), "답글은 그룹·전체 공지로 정할 수 없습니다.");
        Instant start = scope == null ? null : time(startsAt, "startsAt", "시작 일시를 올바르게 입력하세요.");
        Instant end = scope == null ? null : time(endsAt, "endsAt", "끝 일시를 올바르게 입력하세요.");
        if (start != null && end != null && !end.isAfter(start)) {
            throw new BusinessException(HttpStatus.CONFLICT, "endsAt", "끝 일시는 시작 일시 뒤여야 합니다.");
        }
        articles.markWideNotice(id, scope, start, end, scope == null ? null : memberId);
        events.publishEvent(new ArticleFlagsChangedEvent(board.getId(), id));
        var who = users.findById(memberId)
                .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "회원만 공지를 정할 수 있습니다."));
        auditRecorder.recordBoardAction(AuditAction.ARTICLE_GLOBAL_NOTICE, who, board.getId(), id,
                "board=" + board.getCode() + ", scope=" + (scope == null ? "NONE" : scope.name()));
    }

    /** A blank value is no time (at once, or no end). */
    private Instant time(String value, String field, String message) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return displayTime.fromInput(value)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, field, message));
    }
}
