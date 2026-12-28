package com.javaboard.service.board.notice;

import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardNoticePage;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.SiteNoticeView;
import com.javaboard.dto.board.WideNoticePeriod;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.InputPeriods;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;

/**
 * Administrators' notices (게시판 관리 → 공지, menu {@value BoardAdminService#MENU}): a board's list as members see it,
 * inactive boards included, marking a first post as a notice or no longer, and making any post secret or not
 * (비밀글, also as discipline whatever the board's setting). Members with the board's MANAGE do
 * the same on the post ({@link ArticleService#markNotice}), and so may the board's managers signed in to the site.
 */
@Service
public class ArticleNoticeAdminService {

    private final BoardRepository boards;
    private final ArticleQueryService query;
    private final AuditRecorder auditRecorder;
    private final ArticleRepository articles;

    private final ApplicationEventPublisher events;
    private final InputPeriods periods;
    private final DisplayTime displayTime;
    private final AdminMenuAccess menus;

    public ArticleNoticeAdminService(BoardRepository boards, ArticleQueryService query, AuditRecorder auditRecorder,
                                     ArticleRepository articles, ApplicationEventPublisher events, InputPeriods periods,
                                     DisplayTime displayTime, AdminMenuAccess menus) {
        this.events = events;
        this.periods = periods;
        this.displayTime = displayTime;
        this.menus = menus;
        this.articles = articles;
        this.boards = boards;
        this.query = query;
        this.auditRecorder = auditRecorder;
    }

    /**
     * One page of the board's list: its notices (on every page), then its posts (all of them while searching). An
     * administrator who may only look at the menu sees no 1:1 inquiries and searches the titles and authors only, so
     * that no post they may not read is found by its text.
     */
    @Transactional(readOnly = true)
    public BoardNoticePage page(Long boardId, int page, ArticleSearch search) {
        var board = find(boardId);
        var siteNotices = new HashMap<Long, SiteNoticeView>();
        for (var notice : articles.wideNotices(boardId, NoticeScope.SITE)) {
            siteNotices.put(notice.id(), view(notice));
        }
        boolean manages = menus.canManage(BoardAdminService.MENU);
        return new BoardNoticePage(BoardSummary.of(board), query.listWithNotices(board, page, search.readable(manages),
                manages), siteNotices);
    }

    private SiteNoticeView view(WideNoticePeriod notice) {
        var start = notice.startsAt() == null ? "지금부터" : displayTime.formatShort(notice.startsAt());
        var end = notice.endsAt() == null ? "내릴 때까지" : displayTime.formatShort(notice.endsAt());
        return new SiteNoticeView(displayTime.toInput(notice.startsAt()), displayTime.toInput(notice.endsAt()),
                start + " ~ " + end);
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
        articles.markNotice(boardId, articleId, notice);
        events.publishEvent(new ArticleFlagsChangedEvent(boardId, articleId));
        auditRecorder.recordAdminAction(AuditAction.BOARD_NOTICE_UPDATE, String.valueOf(articleId),
                "board=" + board.getCode() + ", notice=" + notice);
        return notice;
    }

    /**
     * Makes a first post a site-wide notice (전체 공지, {@code true}) from {@code startsAt} until {@code endsAt}
     * (datetime-local values in the service time zone; blank: at once, no end), or no longer, as an administrator does
     * on the post ({@link GlobalNoticeService}); {@code adminUserId} is who set it, so it reaches the boards they may
     * ({@link ManagedBoards}: every board for a top administrator). Recorded as {@code BOARD_NOTICE_UPDATE}. Not an
     * edit, so the post's change time stays.
     */
    @Transactional
    public boolean markSiteNotice(Long boardId, Long articleId, boolean siteNotice, String startsAt, String endsAt,
                                  Long adminUserId) {
        var board = find(boardId);
        var article = query.head(board, articleId);
        if (!article.isFirstPost()) {
            throw new BusinessException(HttpStatus.CONFLICT, "답글은 전체 공지로 정할 수 없습니다.");
        }
        var period = siteNotice ? periods.optional(startsAt, endsAt) : new InputPeriods.Period(null, null);
        articles.markWideNotice(boardId, articleId, siteNotice ? NoticeScope.SITE : null, period.startsAt(), period.endsAt(),
                siteNotice ? adminUserId : null);
        events.publishEvent(new ArticleFlagsChangedEvent(boardId, articleId));
        auditRecorder.recordAdminAction(AuditAction.BOARD_NOTICE_UPDATE, String.valueOf(articleId),
                "board=" + board.getCode() + ", scope=" + (siteNotice ? NoticeScope.SITE.name() : "NONE"));
        return siteNotice;
    }

    /**
     * Makes a post secret ({@code true}) or not; recorded as {@code BOARD_SECRET_UPDATE}. Not an edit, so the post's
     * change time stays.
     */
    @Transactional
    public boolean markSecret(Long boardId, Long articleId, boolean secret) {
        var board = find(boardId);
        query.head(board, articleId);
        articles.markSecret(boardId, articleId, secret, false);
        events.publishEvent(new ArticleFlagsChangedEvent(boardId, articleId));
        auditRecorder.recordAdminAction(AuditAction.BOARD_SECRET_UPDATE, String.valueOf(articleId),
                "board=" + board.getCode() + ", secret=" + secret);
        return secret;
    }

    private Board find(Long id) {
        return boards.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
    }
}
