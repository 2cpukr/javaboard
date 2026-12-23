package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/** Administrators' changes ({@code admin_audit_logs}), shown with the endpoint they went through. */
@Service
public class AdminAuditLogReader extends AuditLogReader<AdminAuditLog> {

    public AdminAuditLogReader(AdminAuditLogRepository repository, AuditLogPaging paging) {
        super(repository, paging);
    }

    /** Who changed what must be plain to see here, and its accounts are administrators'. */
    @Override
    protected boolean masked() {
        return false;
    }

    @Override
    protected List<String> searchedAttributes() {
        return List.of("path");
    }

    @Override
    protected void details(AdminAuditLog log, List<AuditLogDetail> lines) {
        lines.add(new AuditLogDetail("HTTP 방식", shown(log.getHttpMethod())));
        lines.add(new AuditLogDetail("대상", log.getTargetType() == null ? "—"
                : log.getTargetType() + (log.getTargetId() == null ? "" : " #" + log.getTargetId())));
    }

    @Override
    protected AuditLogView toView(AdminAuditLog log) {
        return view(log, log.getPath());
    }
}
