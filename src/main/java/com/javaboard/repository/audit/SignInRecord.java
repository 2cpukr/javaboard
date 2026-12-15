package com.javaboard.repository.audit;

import java.time.Instant;

/**
 * One row of a member's sign-in history: only the columns the page shows, read from {@code security_audit_logs}
 * ({@link SecurityAuditLogRepository#findSignIns}).
 */
public record SignInRecord(Instant createdAt, String action, String path, boolean success, String ipAddress,
                           String userAgent, String detail) {
}
