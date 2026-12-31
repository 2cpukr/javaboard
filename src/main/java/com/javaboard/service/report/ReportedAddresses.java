package com.javaboard.service.report;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.member.OpenedPersonal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The IP address a reported post or comment was written from, for the administrators' list only (user request
 * 2027-01-01): read from the board audit log, so it is gone when that is (the log retention settings). Masked until
 * "개인정보 보기" as on the log screens ({@link OpenedPersonal}).
 */
@Service
public class ReportedAddresses {

    private static final List<String> WRITTEN = List.of(AuditAction.ARTICLE_CREATE.name(), AuditAction.ARTICLE_REPLY.name(),
            AuditAction.COMMENT_CREATE.name());

    /** @param logId its row of the board audit log, which stands for it in links */
    public record Address(Long logId, String ip) {
    }

    private final BoardReportRepository reports;
    private final BoardAuditLogRepository logs;
    private final OpenedPersonal opened;

    ReportedAddresses(BoardReportRepository reports, BoardAuditLogRepository logs, OpenedPersonal opened) {
        this.reports = reports;
        this.logs = logs;
        this.opened = opened;
    }

    /** By report id, as the signed-in administrator may see them now; those not known are left out. */
    @Transactional(readOnly = true)
    public Map<Long, Address> of(Collection<Long> reportIds) {
        var shown = new HashMap<Long, Address>();
        whole(reports.findAllById(reportIds)).forEach((id, found) -> shown.put(id, new Address(found.logId(), opened.ip(found.ip()))));
        return shown;
    }

    /** The row's "개인정보 보기". */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long reportId) {
        return reports.findById(reportId).flatMap(report -> Optional.ofNullable(whole(List.of(report)).get(reportId))
                .map(found -> LogPersonal.named(report.getTargetAuthorId(), null, found.ip())));
    }

    private Map<Long, Address> whole(List<BoardReport> found) {
        var ofMembers = found.stream().filter(report -> report.getArticleId() != null && report.getTargetAuthorId() != null).toList();
        if (ofMembers.isEmpty()) {
            return Map.of();
        }
        var written = new HashMap<String, Address>();
        for (var row : logs.findAddresses(ofMembers.stream().map(BoardReport::getTargetAuthorId).distinct().toList(), WRITTEN,
                ofMembers.stream().map(report -> String.valueOf(report.getTargetId())).distinct().toList())) {
            written.put(row[0] + ":" + row[1], new Address((Long) row[2], (String) row[3]));
        }
        var addresses = new HashMap<Long, Address>();
        for (var report : ofMembers) {
            var address = written.get(report.getTargetType() + ":" + report.getTargetId());
            if (address != null) {
                addresses.put(report.getId(), address);
            }
        }
        return addresses;
    }
}
