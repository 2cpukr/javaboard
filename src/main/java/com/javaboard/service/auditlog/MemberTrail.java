package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.service.address.AddressRows;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** What members did with their accounts from an address, signing up and messages first. */
@Component
@Order(70)
public class MemberTrail extends AuditTrail<MemberAuditLog> {

    private static final Map<String, Set<AuditAction>> WORDS = inOrder(List.of(
            Map.entry("가입", Set.of(AuditAction.MEMBER_REGISTER, AuditAction.MEMBER_SOCIAL_REGISTER)),
            Map.entry("쪽지", Set.of(AuditAction.MESSAGE_SEND))));

    public MemberTrail(MemberAuditLogReader reader, AddressRows rows) {
        super(MemberAuditLog.class, "member-audit-logs", reader, rows);
    }

    @Override
    protected String place() {
        return "회원 활동";
    }

    @Override
    protected Map<String, Set<AuditAction>> words() {
        return WORDS;
    }

    @Override
    protected Optional<String> none() {
        return Optional.empty();
    }
}
