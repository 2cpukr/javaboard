package com.javaboard.domain.audit;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;

/**
 * A sign-in or a refused request ({@code security_audit_logs}). Successful sign-ins name the account; a failed
 * sign-in names the account it was tried on when that account exists (the member sees it in 최근 로그인 기록), other
 * failures name none. A failure's detail is a reason code such as BAD_CREDENTIALS.
 */
@Entity
@Table(name = "security_audit_logs")
public class SecurityAuditLog extends AuditLogEntry {

    @Column(nullable = false, length = 255)
    private String path;

    @Column(nullable = false)
    private Boolean success;

    protected SecurityAuditLog() {
    }

    public SecurityAuditLog(User user, AuditAction action, String path, boolean success, AuditOrigin origin, String detail) {
        super(user, action, origin, detail);
        this.path = path;
        this.success = success;
    }

    public String getPath() { return path; }
    public boolean isSuccess() { return Boolean.TRUE.equals(success); }
}
