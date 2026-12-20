package com.javaboard.domain.audit;

import com.javaboard.domain.member.User;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** What a member did to their own account ({@code member_audit_logs}); the member is the user. */
@Entity
@Table(name = "member_audit_logs")
public class MemberAuditLog extends AuditLogEntry {

    protected MemberAuditLog() {
    }

    public MemberAuditLog(User member, AuditActionType action, AuditOrigin origin, String detail) {
        super(member, action, origin, detail);
    }
}
