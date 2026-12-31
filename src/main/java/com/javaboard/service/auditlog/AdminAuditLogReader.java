package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.AdminAuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/** Administrators' changes ({@code admin_audit_logs}), what was changed and at which address behind "더보기". */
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
        lines.add(new AuditLogDetail("대상", namedTarget(log.getTargetType(), log.getTargetId())));
    }

    @Override
    protected String address(AdminAuditLog log) {
        return log.getPath() == null ? null : log.getHttpMethod() + " " + log.getPath();
    }

    @Override
    protected AuditLogView toView(AdminAuditLog log) {
        return view(log, null);
    }
}
