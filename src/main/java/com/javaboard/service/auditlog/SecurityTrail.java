package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.service.address.AddressRows;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** An address's sign-ins and refused requests. */
@Component
@Order(40)
public class SecurityTrail extends AuditTrail<SecurityAuditLog> {

    public static final String MENU = "security-logs";
    private static final String SIGNED_IN = "로그인 성공";
    private static final Map<String, Set<AuditAction>> WORDS = inOrder(List.of(
            Map.entry(SIGNED_IN, Set.of(AuditAction.LOGIN_SUCCESS, AuditAction.ADMIN_LOGIN_SUCCESS, AuditAction.SOCIAL_LOGIN_SUCCESS)),
            Map.entry("로그인 실패", Set.of(AuditAction.LOGIN_FAILURE)),
            Map.entry("접근 거부", Set.of(AuditAction.ACCESS_DENIED))));

    public SecurityTrail(SecurityAuditLogReader reader, AddressRows rows) {
        super(SecurityAuditLog.class, MENU, reader, rows);
    }

    @Override
    protected String place() {
        return "보안 로그";
    }

    @Override
    protected Map<String, Set<AuditAction>> words() {
        return WORDS;
    }

    /** Only who signed in: a failed sign-in names the account someone else may have tried. */
    @Override
    protected Set<Long> members(AddressRows rows, String address, Instant since) {
        return rows.membersWho(SecurityAuditLog.class, "user.id", WORDS.get(SIGNED_IN).stream().map(AuditAction::name)
                .collect(Collectors.toSet()), address, since);
    }

    @Override
    protected Optional<String> none() {
        return Optional.of("로그인도 실패도 없음");
    }
}
