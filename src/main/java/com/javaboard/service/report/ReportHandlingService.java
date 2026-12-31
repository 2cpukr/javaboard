package com.javaboard.service.report;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Handling reports (신고 처리): setting a report's {@link ReportStatus}, with who did it and when. One report stands for
 * its post or comment, so the status goes to every report of that target at once (people reporting the same thing are
 * handled together; a report that arrives afterwards starts {@link ReportStatus#OPEN} and asks to look again).
 * Administrators with the reports menu set any report (admin log {@code REPORT_STATUS_UPDATE}) and mark a report false
 * ({@code REPORT_FALSE_MARK}); a board's managers set only their board's (board log {@code REPORT_HANDLE}), and deleting
 * what was reported finishes its reports ({@link DeletedReports}). All in the same transaction as the change; the
 * managers' notifications of what is handled are read, and the number in their menu follows ({@link BoardTodos}).
 */
@Service
public class ReportHandlingService {

    /** Said to who does not manage the board. */
    public static final String DENIED = "게시판 관리자만 신고를 처리할 수 있습니다.";

    private final BoardReportRepository reports;
    private final MemberRecords users;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final BoardManagers managers;
    private final BoardTodos todos;
    private final List<ReportedKind> kinds;
    private final List<AiHold> held;

    public ReportHandlingService(BoardReportRepository reports, MemberRecords users, CurrentAdmin currentAdmin,
                                 AuditRecorder auditRecorder, BoardManagers managers, BoardTodos todos,
                                 List<ReportedKind> kinds, List<AiHold> held) {
        this.held = held;
        this.reports = reports;
        this.users = users;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.managers = managers;
        this.todos = todos;
        this.kinds = kinds;
    }

    /**
     * An administrator (the reports menu, checked by the caller) sets the status; returns how many reports changed.
     * {@link ReportStatus#DONE} takes a {@link ReportedKind} that still stands down.
     */
    @Transactional
    public int setByAdministrator(Long reportId, ReportStatus status) {
        var report = find(reportId);
        var adminId = currentAdmin.require().getUser().getId();
        if (status == ReportStatus.DONE) {
            kindOf(report).ifPresent(kind -> {
                var place = place(kind, report);
                if (place != null && place.standing()) {
                    kind.takeDown(adminId, report.getTargetId());
                }
            });
        }
        int changed = set(report, status, adminId);
        auditRecorder.recordAdminAction(AuditAction.REPORT_STATUS_UPDATE, String.valueOf(reportId),
                detail("board=" + report.getBoardId(), report, status, changed));
        return changed;
    }

    /** An administrator closes what was reported as secret, or opens it again ({@link ReportedKind}); 409 when neither can be. */
    @Transactional
    public void closeByAdministrator(Long reportId, boolean closed) {
        var report = find(reportId);
        var kind = kindOf(report).filter(found -> {
            var place = place(found, report);
            return place != null && place.standing() && place.closed() != null;
        }).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "비밀로 닫거나 열 수 없는 신고입니다."));
        var adminId = currentAdmin.require().getUser().getId();
        if (closed) {
            kind.close(adminId, report.getTargetId());
        } else {
            kind.open(adminId, report.getTargetId());
        }
    }

    private Optional<ReportedKind> kindOf(BoardReport report) {
        return kinds.stream().filter(kind -> kind.target() == report.getTargetType()).findFirst();
    }

    private static ReportedKind.Place place(ReportedKind kind, BoardReport report) {
        return kind.places(List.of(report.getTargetId())).get(report.getTargetId());
    }

    /**
     * A board manager ({@code manage}: MANAGE on {@code board}) sets the status of a report on that board; another
     * board's report is not found.
     */
    @Transactional
    public int setOnBoard(Board board, Long reportId, ReportStatus status, Long memberId, boolean manage) {
        BoardAccess.require(manage, DENIED);
        var report = on(board, reportId);
        var member = member(memberId);
        int changed = set(report, status, member.getId());
        auditRecorder.recordBoardAction(AuditAction.REPORT_HANDLE, member, board.getId(), reportId,
                detail("board=" + board.getCode(), report, status, changed));
        return changed;
    }

    /**
     * An administrator (the reports menu, checked by the caller) marks one report false (허위신고), a warning to its
     * reporter counted by {@link ReportLimits}, or takes the mark away; its status stays as it is.
     */
    @Transactional
    public void markFalseByAdministrator(Long reportId, boolean falseReport) {
        var report = find(reportId);
        if (report.isByAi()) {
            throw new BusinessException(HttpStatus.CONFLICT, "AI가 올린 신고에는 허위신고를 표시하지 않습니다.");
        }
        report.markFalse(falseReport ? currentAdmin.require().getUser().getId() : null, Instant.now());
        auditRecorder.recordAdminAction(AuditAction.REPORT_FALSE_MARK, String.valueOf(reportId),
                "target=" + report.getTargetType() + ":" + report.getTargetId() + ", false=" + falseReport);
    }

    /**
     * What was reported is being deleted by {@code memberId}: its reports not finished yet (a post's with those of the
     * comments under it, or only those of {@code commentId}) are done, handled by who deletes it.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void finishDeleted(Long boardId, Long articleId, Long commentId, Long memberId) {
        var now = Instant.now();
        int changed = commentId == null ? reports.finishOfArticle(boardId, articleId, memberId, now)
                : reports.finishOf(ReportTarget.COMMENT, commentId, memberId, now);
        if (changed == 0) {
            return;
        }
        var target = commentId == null ? ReportTarget.ARTICLE : ReportTarget.COMMENT;
        var ids = commentId == null ? reports.findIdsOfArticle(boardId, articleId) : reports.findIdsOf(target, commentId);
        handled(ids);
        auditRecorder.recordBoardAction(AuditAction.REPORT_HANDLE, member(memberId), boardId, ids.getFirst(),
                "board=" + boardId + ", target=" + target + ":" + (commentId == null ? articleId : commentId)
                        + ", status=" + ReportStatus.DONE + ", reports=" + changed + ", deleted=true");
    }

    private int set(BoardReport report, ReportStatus status, Long handlerId) {
        int changed = reports.setStatus(report.getTargetType(), report.getTargetId(), status, handlerId, Instant.now());
        if (status == ReportStatus.OPEN) {
            todos.changed();
        } else {
            handled(reports.findIdsOf(report.getTargetType(), report.getTargetId()));
        }
        if (status == ReportStatus.NO_ACTION) {
            held.stream().filter(hold -> hold.target() == report.getTargetType()).toList()
                    .forEach(hold -> hold.cleared(report.getTargetId(), handlerId));
        }
        return changed;
    }

    /** Nobody has to look at these reports any more, whichever of them the managers were told of. */
    private void handled(List<Long> reportIds) {
        managers.done(NotificationType.REPORT, reportIds);
        todos.changed();
    }

    /** The report, when it is of this board. */
    BoardReport on(Board board, Long reportId) {
        var report = find(reportId);
        if (!board.getId().equals(report.getBoardId())) {
            throw missing();
        }
        return report;
    }

    private User member(Long id) {
        return users.find(id).orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, DENIED));
    }

    private BoardReport find(Long reportId) {
        return reports.findById(reportId).orElseThrow(ReportHandlingService::missing);
    }

    private static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "신고를 찾을 수 없습니다.");
    }

    private static String detail(String board, BoardReport report, ReportStatus status, int changed) {
        return board + ", target=" + report.getTargetType() + ":" + report.getTargetId() + ", status=" + status
                + ", reports=" + changed;
    }
}
