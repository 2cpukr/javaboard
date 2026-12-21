package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditActionType;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.MemberAuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Members' own account actions ({@code member_audit_logs}). */
@Service
public class MemberAuditLogReader extends AuditLogReader<MemberAuditLog> {

    private final MemberAuditLogRepository memberLogs;

    public MemberAuditLogReader(MemberAuditLogRepository repository, AuditLogPaging paging) {
        super(repository, paging);
        this.memberLogs = repository;
    }

    /** How many times the member did {@code action} since then (e.g. blocks a day, {@code BlockLimits}). */
    @Transactional(readOnly = true)
    public long countSince(Long userId, AuditActionType action, Instant since) {
        return memberLogs.countActions(userId, action.name(), since);
    }

    @Override
    protected AuditLogView toView(MemberAuditLog log) {
        return view(log, null);
    }
}
