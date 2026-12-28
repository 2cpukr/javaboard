package com.javaboard.service.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.report.BoardReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * The reports of a {@link ReportedKind}, for the feature it belongs to: kept with all others in {@code board_reports},
 * without a board or a reason. Who may report is up to {@link ReportLimits}.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class KindReports {

    private final BoardReportRepository reports;

    public KindReports(BoardReportRepository reports) {
        this.reports = reports;
    }

    /** Whether the member reported it, however that was handled. */
    public boolean reported(ReportTarget kind, Long id, Long memberId) {
        return reports.existsByTargetTypeAndTargetIdAndReporterId(kind, id, memberId);
    }

    public void add(ReportTarget kind, Long id, Long authorId, String summary, Long memberId) {
        reports.save(BoardReport.ofKind(kind, id, authorId, summary, memberId));
    }

    /** Who reported it since then, as far as the reports count: not finished by an administrator and not marked false. */
    public List<Long> counted(ReportTarget kind, Long id, Instant since) {
        return reports.findCountedReporters(kind, id, since, List.of(ReportStatus.OPEN, ReportStatus.ON_HOLD));
    }

    /** {@link #counted}, and those already finished while it stayed (closed, not taken down). */
    public List<Long> countedOrDone(ReportTarget kind, Long id, Instant since) {
        return reports.findCountedReporters(kind, id, since, List.of(ReportStatus.OPEN, ReportStatus.ON_HOLD, ReportStatus.DONE));
    }

    /** It was opened again: its reports are over without anything done, also those finished when it was closed. */
    public void dismiss(ReportTarget kind, Long id, Long handlerId) {
        reports.dismissOf(kind, id, handlerId, Instant.now());
    }

    /** It was taken down or closed, by {@code handlerId} or, {@code null}, by its reports: those not finished are done. */
    public void finish(ReportTarget kind, Long id, Long handlerId) {
        reports.finishOf(kind, id, handlerId, Instant.now());
    }
}
