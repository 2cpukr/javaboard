package com.javaboard.service.report;

import com.javaboard.service.member.level.MemberLevelGuard;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.domain.common.Summary;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.report.ReportForm;
import com.javaboard.dto.report.ReportTargetView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.comment.CommentQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Members reporting (신고) posts and comments on boards that use it: a member who may read the board reports another
 * member's post or comment once, with one of {@link ReportReasons} or "기타" and what is wrong (required for "기타").
 * Reports are kept in {@code board_reports} for administrators; nothing happens to the post by itself. A member
 * reports only as {@link ReportLimits} allows. The board's managers are told ({@link NotificationType#REPORT}, leading to
 * the board's report list; the reporter is not named) of the first report of a post or comment, not again while it waits.
 */
@Service
public class BoardReportService {

    private final BoardReportRepository reports;
    private final ArticleQueryService articles;
    private final CommentQueryService comments;
    private final ReportReasons reasons;

    private final MemberLevelGuard levels;
    private final ReportLimits limits;
    private final BoardManagers managers;
    private final BoardTodos todos;

    public BoardReportService(BoardReportRepository reports, ArticleQueryService articles, CommentQueryService comments,
                              ReportReasons reasons, MemberLevelGuard levels, ReportLimits limits, BoardManagers managers,
                              BoardTodos todos) {
        this.managers = managers;
        this.todos = todos;
        this.levels = levels;
        this.limits = limits;
        this.reports = reports;
        this.articles = articles;
        this.comments = comments;
        this.reasons = reasons;
    }

    /** The report page of a post ({@code commentId} null) or one of its comments. */
    @Transactional(readOnly = true)
    public ReportTargetView target(Board board, Long articleId, Long commentId, Long memberId, BoardPermissions permissions) {
        var target = open(board, articleId, commentId, memberId, permissions);
        boolean reported = reports.existsByTargetTypeAndTargetIdAndReporterId(target.type(), target.id(), memberId);
        return new ReportTargetView(target.type(), articleId, commentId, Summary.of(target.text(), BoardReport.SUMMARY_LENGTH),
                reasons.list(), reported, !reported && !limits.allows(memberId, target.authorId()));
    }

    /** Records the report; 409 when the member reported it already, 400 for an unknown reason or "기타" without text. */
    @Transactional
    public void report(Board board, Long articleId, Long commentId, Long memberId, ReportForm form,
                       BoardPermissions permissions) {
        var target = open(board, articleId, commentId, memberId, permissions);
        var reason = reasons.checked(form);
        if (reports.existsByTargetTypeAndTargetIdAndReporterId(target.type(), target.id(), memberId)) {
            throw alreadyReported(target.type());
        }
        limits.require(memberId, target.authorId());
        var report = reports.saveAndFlush(target.comment() == null
                ? BoardReport.of(target.article(), memberId, reason, form.getDetail())
                : BoardReport.of(target.comment(), memberId, reason, form.getDetail()));
        todos.changed();
        if (reports.countOpenOf(target.type(), target.id()) == 1) {
            managers.tell(board.getId(), NotificationType.REPORT, List.of(memberId), report.getId(),
                    "/boards/" + board.getCode() + "/reports", target.type().label() + " 신고, " + board.getName());
        }
    }

    /** "이미 신고한 게시글입니다." as a 409. */
    public static BusinessException alreadyReported(ReportTarget type) {
        return new BusinessException(HttpStatus.CONFLICT, "이미 신고한 " + type.label() + "입니다.");
    }

    private record Target(Article article, ArticleComment comment) {
        ReportTarget type() { return comment == null ? ReportTarget.ARTICLE : ReportTarget.COMMENT; }
        Long id() { return comment == null ? article.getId() : comment.getId(); }
        String text() { return comment == null ? article.getTitle() : comment.getContent(); }
        Long authorId() { return comment == null ? article.getAuthorId() : comment.getAuthorId(); }
    }

    /** The post or comment, when this member may report it. */
    private Target open(Board board, Long articleId, Long commentId, Long memberId, BoardPermissions permissions) {
        if (!board.isReportable()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 게시판은 신고 기능을 쓰지 않습니다.");
        }
        levels.requireMember(memberId);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        var article = articles.findVisible(board, articleId, memberId, permissions.manage());
        var target = new Target(article, commentId == null ? null : comments.find(board.getId(), articleId, commentId));
        if (target.comment() != null && (target.comment().isDeleted()
                || !SecretAccess.sees(target.comment(), memberId, permissions.manage()))) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다.");
        }
        if (target.comment() != null && target.comment().getSiteWriter() != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "사이트가 쓴 댓글은 신고할 수 없습니다.");
        }
        boolean own = target.comment() == null ? article.isWrittenBy(memberId) : target.comment().isWrittenBy(memberId);
        if (own) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내가 쓴 " + target.type().label() + "은 신고할 수 없습니다.");
        }
        return target;
    }
}
