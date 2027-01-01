package com.javaboard.service.report;

import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 마이페이지 "신고": the posts, comments and received messages the member reported and where handling stands, seen only by them (the
 * reported member is never told). Offered only while some open board takes reports ({@link #open()}).
 */
@Service
public class MyReports {

    public static final int PAGE_SIZE = 20;

    /** One row: what was reported (게시글, 댓글, 쪽지), its summary as saved, the reason, the state, when, and where it is. */
    public record Row(String kind, String summary, String reason, String status, boolean open, String time,
                      String href) {
    }

    private final BoardReportRepository reports;
    private final BoardRepository boards;
    private final DisplayTime displayTime;
    private final ReportRules rules;

    public MyReports(BoardReportRepository reports, BoardRepository boards, DisplayTime displayTime, ReportRules rules) {
        this.rules = rules;
        this.reports = reports;
        this.boards = boards;
        this.displayTime = displayTime;
    }

    /** Whether reporting is on anywhere (received messages, or a board that is open and takes reports). */
    @Transactional(readOnly = true)
    public boolean open() {
        return rules.messages() || boards.existsByUseReportTrueAndActiveTrue();
    }

    /** How many reports the member made, 0 while reporting is off. */
    @Transactional(readOnly = true)
    public long count(Long userId) {
        long made = reports.countByReporterId(userId);
        return made > 0 && open() ? made : 0;
    }

    /** The member's reports, newest first, a page (1-based) at a time. */
    @Transactional(readOnly = true)
    public Page<Row> page(Long userId, int page) {
        var rows = reports.findByReporter(userId, PageRequest.of(PageNavigation.index(page), PAGE_SIZE));
        if (rows.getTotalPages() > 0 && rows.getNumber() >= rows.getTotalPages()) {
            rows = reports.findByReporter(userId, PageRequest.of(rows.getTotalPages() - 1, PAGE_SIZE));
        }
        return rows.map(row -> new Row(row.targetType().label(), row.targetSummary(), row.reason(),
                row.status().label(), row.status() == ReportStatus.OPEN, displayTime.formatShort(row.createdAt()),
                href(row.targetType(), row.boardCode(), row.articleId(), row.targetId())));
    }

    private static String href(ReportTarget target, String board, Long articleId, Long targetId) {
        if (target == ReportTarget.MESSAGE) {
            return "/messages/" + targetId;
        }
        if (target == ReportTarget.VOTE) {
            return "/games/vote";
        }
        if (board == null) {
            return null;
        }
        return target == ReportTarget.COMMENT ? PostLinks.comment(board, articleId, targetId)
                : PostLinks.post(board, articleId);
    }
}
