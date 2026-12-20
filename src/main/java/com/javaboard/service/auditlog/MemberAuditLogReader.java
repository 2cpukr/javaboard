package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import org.springframework.stereotype.Service;

/** Members' own account actions ({@code member_audit_logs}). */
@Service
public class MemberAuditLogReader extends AuditLogReader<MemberAuditLog> {

    public MemberAuditLogReader(MemberAuditLogRepository repository, AuditLogPaging paging) {
        super(repository, paging);
    }

    @Override
    protected AuditLogView toView(MemberAuditLog log) {
        return view(log, null);
    }
}
