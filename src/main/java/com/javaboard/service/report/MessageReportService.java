package com.javaboard.service.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.domain.common.Summary;
import com.javaboard.dto.message.ReceivedMessage;
import com.javaboard.dto.report.ReportForm;
import com.javaboard.dto.report.ReportTargetView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.message.MessageQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Members reporting (신고) a message they received, while the site allows it ({@link ReportRules#messages()}): like a
 * post's report (reasons, once per message, {@link ReportLimits}), kept in {@code board_reports} as target
 * {@link ReportTarget#MESSAGE} without a board, with its sender as the author and the start of its title and text.
 */
@Service
public class MessageReportService {

    private final BoardReportRepository reports;
    private final MessageQueryService messages;
    private final ReportReasons reasons;
    private final ReportRules rules;
    private final ReportLimits limits;

    public MessageReportService(BoardReportRepository reports, MessageQueryService messages, ReportReasons reasons,
                                ReportRules rules, ReportLimits limits) {
        this.reports = reports;
        this.messages = messages;
        this.reasons = reasons;
        this.rules = rules;
        this.limits = limits;
    }

    /** Whether received messages may be reported (the button on a received message). */
    public boolean enabled() {
        return rules.messages();
    }

    /** The report page of a received message. */
    @Transactional(readOnly = true)
    public ReportTargetView target(Long memberId, Long messageId) {
        var message = open(memberId, messageId);
        boolean reported = reports.existsByTargetTypeAndTargetIdAndReporterId(ReportTarget.MESSAGE, messageId, memberId);
        return new ReportTargetView(ReportTarget.MESSAGE, null, null,
                Summary.of(message.title(), BoardReport.SUMMARY_LENGTH), reasons.list(), reported,
                !reported && !limits.allows(memberId, message.senderId()));
    }

    /** Records the report; 409 when the member reported it already, 400 for an unknown reason or "기타" without text. */
    @Transactional
    public void report(Long memberId, Long messageId, ReportForm form) {
        var message = open(memberId, messageId);
        var reason = reasons.checked(form);
        if (reports.existsByTargetTypeAndTargetIdAndReporterId(ReportTarget.MESSAGE, messageId, memberId)) {
            throw BoardReportService.alreadyReported(ReportTarget.MESSAGE);
        }
        limits.require(memberId, message.senderId());
        reports.saveAndFlush(BoardReport.ofMessage(message.id(), message.senderId(), message.title(), message.content(),
                memberId, reason, form.getDetail()));
    }

    private ReceivedMessage open(Long memberId, Long messageId) {
        if (!rules.messages()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "쪽지 신고 기능을 쓰지 않습니다.");
        }
        var message = messages.received(memberId, messageId);
        if (memberId.equals(message.senderId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내가 보낸 쪽지는 신고할 수 없습니다.");
        }
        return message;
    }
}
