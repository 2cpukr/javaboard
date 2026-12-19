package com.javaboard.service.report;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardReport;
import com.javaboard.domain.board.ReportStatus;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardReportRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardAccess;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Handling reports (신고 처리): setting a report's {@link ReportStatus}, with who did it and when. One report stands for
 * its post or comment, so the status goes to every report of that target at once (people reporting the same thing are
 * handled together; a report that arrives afterwards starts {@link ReportStatus#OPEN} and asks to look again).
 * Administrators with the reports menu set any report (admin log {@code REPORT_STATUS_UPDATE}) and mark a report false
 * ({@code REPORT_FALSE_MARK}); a board's managers set
 * only their board's (board log {@code REPORT_HANDLE}). Both in the same transaction as the change.
 */
@Service
public class ReportHandlingService {

    private final BoardReportRepository reports;
    private final UserRepository users;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public ReportHandlingService(BoardReportRepository reports, UserRepository users, CurrentAdmin currentAdmin,
                                 AuditRecorder auditRecorder) {
        this.reports = reports;
        this.users = users;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** An administrator (the reports menu, checked by the caller) sets the status; returns how many reports changed. */
    @Transactional
    public int setByAdministrator(Long reportId, ReportStatus status) {
        var report = find(reportId);
        int changed = set(report, status, currentAdmin.require().getUser().getId());
        auditRecorder.recordAdminAction(AuditAction.REPORT_STATUS_UPDATE, String.valueOf(reportId),
                detail("board=" + report.getBoardId(), report, status, changed));
        return changed;
    }

    /**
     * A board manager ({@code manage}: MANAGE on {@code board}) sets the status of a report on that board; another
     * board's report is not found.
     */
    @Transactional
    public int setOnBoard(Board board, Long reportId, ReportStatus status, Long memberId, boolean manage) {
        BoardAccess.require(manage, "게시판 관리자만 신고를 처리할 수 있습니다.");
        var report = find(reportId);
        if (!board.getId().equals(report.getBoardId())) {
            throw missing();
        }
        var member = users.findById(memberId).orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN,
                "게시판 관리자만 신고를 처리할 수 있습니다."));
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
        report.markFalse(falseReport ? currentAdmin.require().getUser().getId() : null, Instant.now());
        auditRecorder.recordAdminAction(AuditAction.REPORT_FALSE_MARK, String.valueOf(reportId),
                "target=" + report.getTargetType() + ":" + report.getTargetId() + ", false=" + falseReport);
    }

    private int set(BoardReport report, ReportStatus status, Long handlerId) {
        return reports.setStatus(report.getTargetType(), report.getTargetId(), status, handlerId, Instant.now());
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
