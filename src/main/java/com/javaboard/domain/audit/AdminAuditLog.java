package com.javaboard.domain.audit;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.*;

/** An administrator's change ({@code admin_audit_logs}): the endpoint it went through and the record it changed. */
@Entity
@Table(name = "admin_audit_logs")
public class AdminAuditLog extends AuditLogEntry {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_user_id")
    private AdminUser adminUser;

    @Column(name = "http_method", length = 10)
    private String httpMethod;

    @Column(nullable = false, length = 255)
    private String path;

    @Column(name = "target_type", length = 50)
    private String targetType;

    @Column(name = "target_id", length = 100)
    private String targetId;

    protected AdminAuditLog() {
    }

    public AdminAuditLog(User user, AdminUser adminUser, AuditActionType action, String targetId, AuditOrigin origin,
                         String detail) {
        super(user, action, origin, detail);
        this.adminUser = adminUser;
        this.httpMethod = action.httpMethod();
        this.path = action.path();
        this.targetType = action.targetType();
        this.targetId = targetId;
    }

    public AdminUser getAdminUser() { return adminUser; }
    public String getHttpMethod() { return httpMethod; }
    public String getPath() { return path; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
}
