package com.javaboard.service.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.comment.HeldComments;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** Where the comments the AI closed ({@link AiHeldComments}) stand, for their authors. */
@Component
class AiHeldCommentNotes implements HeldComments {

    private final BoardReportRepository reports;

    AiHeldCommentNotes(BoardReportRepository reports) {
        this.reports = reports;
    }

    @Override
    public Map<Long, String> notes(Collection<Long> commentIds) {
        return reports.findByTargetTypeAndTargetIdInAndHoldsPostTrue(ReportTarget.COMMENT, commentIds).stream()
                .collect(Collectors.toMap(BoardReport::getTargetId, report -> AiHeldPosts.Note.of(report).name(), (one, same) -> one));
    }
}
