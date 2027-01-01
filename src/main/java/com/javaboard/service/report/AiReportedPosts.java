package com.javaboard.service.report;

import com.javaboard.domain.report.ReportStatus;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.ReportedAds;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/** The posts the AI reported ({@link AiReports}), as the boards ask for them. */
@Component
class AiReportedPosts implements ReportedAds {

    private final BoardReportRepository reports;

    AiReportedPosts(BoardReportRepository reports) {
        this.reports = reports;
    }

    @Override
    public boolean reported(Long articleId) {
        return reports.existsByTargetTypeAndTargetIdAndByAiTrueAndStatusNot(ReportTarget.ARTICLE, articleId, ReportStatus.NO_ACTION);
    }

    @Override
    public Set<Long> confirmed(Collection<Long> articleIds) {
        return articleIds.isEmpty() ? Set.of() : Set.copyOf(reports.findConfirmedByAi(ReportTarget.ARTICLE, articleIds));
    }
}
