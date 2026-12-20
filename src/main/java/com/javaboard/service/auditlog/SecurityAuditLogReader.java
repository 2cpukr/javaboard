package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Sign-ins and refused requests ({@code security_audit_logs}), shown with the path and the outcome. */
@Service
public class SecurityAuditLogReader extends AuditLogReader<SecurityAuditLog> {

    private final SecurityAuditLogRepository repository;

    public SecurityAuditLogReader(SecurityAuditLogRepository repository, AuditLogPaging paging) {
        super(repository, paging);
        this.repository = repository;
    }

    /** Number of sign-ins ({@code success}) or refused requests since {@code since}. */
    @Transactional(readOnly = true)
    /** Successes and failures since then, counted in one query. */
    public Counts countSince(Instant since) {
        long successes = 0;
        long failures = 0;
        for (var row : repository.countBySuccessSince(since)) {
            if (Boolean.TRUE.equals(row[0])) {
                successes = ((Number) row[1]).longValue();
            } else {
                failures += ((Number) row[1]).longValue();
            }
        }
        return new Counts(successes, failures);
    }

    public record Counts(long successes, long failures) {
    }

    @Override
    protected List<String> searchedAttributes() {
        return List.of("path");
    }

    /** Only sign-ins and other successes, or only failures (wrong passwords, refused requests). */
    @Override
    protected void narrow(AuditLogFilter filter, Root<SecurityAuditLog> root, CriteriaBuilder cb, List<Predicate> conditions) {
        if (filter.success() != null) {
            conditions.add(cb.equal(root.get("success"), filter.success()));
        }
    }

    @Override
    protected AuditLogView toView(SecurityAuditLog log) {
        return view(log, log.getPath(), log.isSuccess());
    }
}
